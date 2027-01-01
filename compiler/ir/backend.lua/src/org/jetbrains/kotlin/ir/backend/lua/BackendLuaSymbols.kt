/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua

import org.jetbrains.kotlin.backend.common.extensions.DeclarationFinder
import org.jetbrains.kotlin.backend.common.ir.PreSerializationKlibSymbols
import org.jetbrains.kotlin.backend.common.ir.PreSerializationSymbols
import org.jetbrains.kotlin.backend.common.ir.findSharedVariableBoxClass
import org.jetbrains.kotlin.builtins.StandardNames
import org.jetbrains.kotlin.ir.*
import org.jetbrains.kotlin.ir.backend.lua.lower.LuaTypeFactory
import org.jetbrains.kotlin.ir.backend.lua.lower.needsTestRunner
import org.jetbrains.kotlin.ir.backend.lua.runtime.LuaRuntimeIntrinsic
import org.jetbrains.kotlin.ir.backend.lua.runtime.LuaUnsignedKind
import org.jetbrains.kotlin.ir.backend.lua.runtime.LuaArrayKind
import org.jetbrains.kotlin.ir.declarations.IrClass
import org.jetbrains.kotlin.ir.declarations.IrConstructor
import org.jetbrains.kotlin.ir.declarations.IrLocalDelegatedProperty
import org.jetbrains.kotlin.ir.declarations.IrModuleFragment
import org.jetbrains.kotlin.ir.declarations.IrSimpleFunction
import org.jetbrains.kotlin.ir.expressions.IrCall
import org.jetbrains.kotlin.ir.expressions.IrClassReference
import org.jetbrains.kotlin.ir.expressions.IrConstructorCall
import org.jetbrains.kotlin.ir.expressions.IrGetClass
import org.jetbrains.kotlin.ir.expressions.IrStatementOrigin
import org.jetbrains.kotlin.ir.symbols.IrClassSymbol
import org.jetbrains.kotlin.ir.symbols.IrSimpleFunctionSymbol
import org.jetbrains.kotlin.ir.symbols.UnsafeDuringIrConstructionAPI
import org.jetbrains.kotlin.ir.types.IrDynamicType
import org.jetbrains.kotlin.ir.types.IrType
import org.jetbrains.kotlin.ir.types.classOrNull
import org.jetbrains.kotlin.ir.types.isBoolean
import org.jetbrains.kotlin.ir.types.isInt
import org.jetbrains.kotlin.ir.types.isNothing
import org.jetbrains.kotlin.ir.types.isNullableAny
import org.jetbrains.kotlin.ir.types.makeNullable
import org.jetbrains.kotlin.ir.util.classId
import org.jetbrains.kotlin.ir.util.companionObject
import org.jetbrains.kotlin.ir.util.constructedClass
import org.jetbrains.kotlin.ir.util.functions
import org.jetbrains.kotlin.ir.util.getPropertyGetter
import org.jetbrains.kotlin.ir.util.getSimpleFunction
import org.jetbrains.kotlin.ir.util.hasShape
import org.jetbrains.kotlin.ir.util.isAnnotationClass
import org.jetbrains.kotlin.ir.util.primaryConstructor
import org.jetbrains.kotlin.ir.util.properties
import org.jetbrains.kotlin.ir.util.isKFunction
import org.jetbrains.kotlin.ir.util.isKSuspendFunction
import org.jetbrains.kotlin.ir.util.isTypeOfIntrinsic
import org.jetbrains.kotlin.ir.visitors.IrTypeVisitorVoid
import org.jetbrains.kotlin.ir.visitors.acceptChildrenVoid
import org.jetbrains.kotlin.name.CallableId
import org.jetbrains.kotlin.name.ClassId
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.name.Name
import org.jetbrains.kotlin.name.StandardClassIds
import org.jetbrains.kotlin.util.OperatorNameConventions

@OptIn(UnsafeDuringIrConstructionAPI::class, InternalSymbolFinderAPI::class)
class BackendLuaSymbols(val builtIns: IrBuiltIns, private val finder: DeclarationFinder) :
    PreSerializationSymbols.Impl(builtIns), PreSerializationKlibSymbols {
    // Metadata-only compilations need no runtime classes. Resolve each symbol when a pass requests it.
    override val genericSharedVariableBox: PreSerializationKlibSymbols.SharedVariableBoxClassInfo by lazy {
        findSharedVariableBoxClass(null)
    }
    override val syntheticConstructorMarker: IrClassSymbol by lazy {
        ClassId(StandardNames.KOTLIN_INTERNAL_FQ_NAME, Name.identifier("SyntheticConstructorMarker")).classSymbol()
    }
    val lateinitThrower: IrSimpleFunctionSymbol? by lazy {
        val name = Name.identifier(PreSerializationKlibSymbols.THROW_UNINITIALIZED_PROPERTY_ACCESS_NAME)
        finder.findFunctions(CallableId(StandardNames.KOTLIN_INTERNAL_FQ_NAME, name)).singleOrNull()
    }
    override val throwUninitializedPropertyAccessException: IrSimpleFunctionSymbol get() = requireNotNull(lateinitThrower)
    override val throwUnsupportedOperationException: IrSimpleFunctionSymbol by
            internalFunction(PreSerializationKlibSymbols.THROW_UNSUPPORTED_OPERATION_NAME)
    override val coroutineContextGetter: IrSimpleFunctionSymbol by CallableId(
        StandardNames.COROUTINES_PACKAGE_FQ_NAME, Name.identifier(PreSerializationKlibSymbols.COROUTINE_CONTEXT_NAME)
    ).getterSymbol()
    override val suspendCoroutineUninterceptedOrReturn: IrSimpleFunctionSymbol by
            luaInternal("suspendCoroutineUninterceptedOrReturn").functionSymbol()
    override val coroutineGetContext: IrSimpleFunctionSymbol by
            luaInternal(PreSerializationKlibSymbols.GET_COROUTINE_CONTEXT_NAME).functionSymbol()

    private fun internalFunction(name: String): Lazy<IrSimpleFunctionSymbol> =
        CallableId(StandardNames.KOTLIN_INTERNAL_FQ_NAME, Name.identifier(name)).functionSymbol()

    private fun luaInternal(name: String): CallableId = CallableId(FqName("kotlin.lua.internal"), Name.identifier(name))

    private fun precondition(name: String): Lazy<IrSimpleFunctionSymbol?> = lazy {
        finder.findFunctions(CallableId(FqName("kotlin"), Name.identifier(name))).singleOrNull {
            it.owner.parameters.singleOrNull()?.type?.isBoolean() == true
        }
    }

    val requireSymbol: IrSimpleFunctionSymbol? by precondition("require")
    val checkSymbol: IrSimpleFunctionSymbol? by precondition("check")
    val throwNoWhenBranchMatchedException: IrSimpleFunctionSymbol? by lazy {
        finder.findFunctions(StandardClassIds.Callables.throwNoWhenBranchMatchedException).singleOrNull()
    }

    val printlnSymbols: Set<IrSimpleFunctionSymbol> by lazy {
        finder.findFunctions(CallableId(FqName("kotlin.io"), Name.identifier("println"))).filterTo(mutableSetOf()) {
            val parameters = it.owner.parameters
            parameters.isEmpty() || parameters.singleOrNull()?.type?.isNullableAny() == true
        }
    }

    val appendResults: IrSimpleFunctionSymbol? by lazy {
        finder.findFunctions(luaInternal("appendResults")).singleOrNull {
            val parameters = it.owner.parameters
            parameters.size == 3 && parameters[0].type is IrDynamicType && parameters[1].type.isInt() &&
                    parameters[2].varargElementType is IrDynamicType && it.owner.returnType.isInt()
        }
    }

    val runtimeFunctions: Map<LuaRuntimeIntrinsic, IrSimpleFunctionSymbol> by lazy {
        LuaRuntimeIntrinsic.entries.mapNotNull { intrinsic ->
            val function = when (intrinsic) {
                LuaRuntimeIntrinsic.ARRAY_VIEW -> finder.findFunctions(
                    CallableId(StandardClassIds.BASE_COLLECTIONS_PACKAGE, Name.identifier(intrinsic.functionName))
                ).singleOrNull()
                LuaRuntimeIntrinsic.ENUM_ENTRIES, LuaRuntimeIntrinsic.ENUM_ENTRIES_INTRINSIC -> {
                    val id = CallableId(StandardClassIds.BASE_ENUMS_PACKAGE, Name.identifier(intrinsic.functionName))
                    // The common metadata and platform KLIB can both supply this signature.
                    finder.findFunctions(id).firstOrNull { symbol ->
                        val parameters = symbol.owner.parameters
                        if (intrinsic == LuaRuntimeIntrinsic.ENUM_ENTRIES_INTRINSIC) parameters.isEmpty()
                        else parameters.singleOrNull()?.type?.classOrNull == builtIns.arrayClass
                    }
                }
                else -> finder.findFunctions(luaInternal(intrinsic.functionName)).singleOrNull()
            }
            function?.let { intrinsic to it }
        }.toMap()
    }

    fun testFunctions(module: IrModuleFragment): List<IrSimpleFunctionSymbol> {
        if (!module.needsTestRunner()) return emptyList()
        return listOf("configureTests", "suite", "test", "finishTests").flatMap { name ->
            finder.findFunctions(CallableId(FqName("kotlin.test"), Name.identifier(name)))
        }
    }

    // Linking a factory also brings in its class, metatable and methods.
    // Avoid these locals when the program does not need the corresponding object.
    fun requiredRuntimeFunctions(modules: List<IrModuleFragment>): Collection<IrSimpleFunctionSymbol> {
        val annotations = mutableSetOf<IrClass>()
        val annotationArrays = mutableSetOf<IrClassSymbol>()
        var needsEnumEntries = false
        var needsCoroutines = false
        var needsChar = false
        var needsArrayView = false
        var needsClassReferences = false
        var needsLocalPropertyAccess = false
        var needsWhenSubject = false
        var needsNothingValue = false
        var needsTypeOf = false
        val requiredIterators = mutableSetOf<LuaRuntimeIntrinsic>()
        val unsignedIterators = mutableSetOf<LuaRuntimeIntrinsic>()
        var erasedIteration = false
        val requiredMembers = mutableSetOf<LuaRuntimeIntrinsic>()
        val visitor = object : IrTypeVisitorVoid() {
            override fun visitSimpleFunction(declaration: IrSimpleFunction) {
                if (declaration.isSuspend) needsCoroutines = true
                super.visitSimpleFunction(declaration)
            }

            override fun visitLocalDelegatedProperty(declaration: IrLocalDelegatedProperty) {
                needsLocalPropertyAccess = true
                super.visitLocalDelegatedProperty(declaration)
            }

            override fun visitGetClass(expression: IrGetClass) {
                needsClassReferences = true
                super.visitGetClass(expression)
            }

            override fun visitClassReference(expression: IrClassReference) {
                needsClassReferences = true
                super.visitClassReference(expression)
            }

            override fun visitConstructor(declaration: IrConstructor) {
                // Only instantiated annotations need their default arguments.
                if (!declaration.constructedClass.isAnnotationClass) super.visitConstructor(declaration)
            }

            override fun visitConstructorCall(expression: IrConstructorCall) {
                val klass = expression.symbol.takeIf { it.isBound }?.owner?.constructedClass
                if (klass?.isAnnotationClass == true && annotations.add(klass)) {
                    klass.primaryConstructor?.acceptChildrenVoid(this)
                    for (property in klass.properties) {
                        val type = property.getter?.returnType?.classOrNull ?: continue
                        if (type in arrayKinds) annotationArrays += type
                        if (arrayKinds[type] in unsignedArrayIterators) needsArrayView = true
                    }
                }
                if (isUnsignedArrayView(expression)) needsArrayView = true
                super.visitConstructorCall(expression)
            }

            override fun visitCall(expression: IrCall) {
                if (expression.symbol.isTypeOfIntrinsic()) needsTypeOf = true
                if (expression.symbol == throwNoWhenBranchMatchedException) needsWhenSubject = true
                if (expression.type.isNothing()) needsNothingValue = true
                if (expression.symbol == builtIns.dataClassArrayMemberToStringSymbol &&
                    expression.arguments.single()?.type?.classOrNull == builtIns.charArray
                ) needsChar = true
                if (expression.symbol in unsignedArrayStorage) needsArrayView = true
                if (expression.symbol.isBound) {
                    val callee = expression.symbol.owner
                    if (callee.isSuspend) needsCoroutines = true
                    val owner = callee.parent as? IrClass
                    if (owner?.classId == StandardClassIds.Collection || isUnsignedArrayMember(callee)) {
                        unsignedArrayMembers[callee.name]?.let { requiredMembers += it }
                    }
                    if (callee.name == OperatorNameConventions.ITERATOR) {
                        when (owner?.classId) {
                            StandardClassIds.Iterable, StandardClassIds.Collection -> erasedIteration = true
                        }
                    }
                }
                if (!needsEnumEntries) {
                    val result = expression.type.classOrNull
                    needsEnumEntries = result != null && result.isBound && result.owner.classId == StandardClassIds.EnumEntries
                }
                if (expression.origin != IrStatementOrigin.FOR_LOOP_ITERATOR) {
                    arrayIterators[expression.symbol]?.let { requiredIterators += it }
                }
                super.visitCall(expression)
            }

            override fun visitType(container: IrElement, type: IrType) {
                if (type.classOrNull == builtIns.charClass) needsChar = true
                unsignedArrayIterators[arrayKinds[type.classOrNull]]?.let { unsignedIterators += it }
            }
        }
        modules.forEach { it.acceptChildrenVoid(visitor) }
        // Unlike signed primitive arrays, unsigned arrays implement Iterable. An
        // interface call can need a factory even without a direct array.iterator().
        val needsMembership = LuaRuntimeIntrinsic.UNSIGNED_ARRAY_CONTAINS in requiredMembers ||
                LuaRuntimeIntrinsic.UNSIGNED_ARRAY_CONTAINS_ALL in requiredMembers
        if (erasedIteration || needsMembership) requiredIterators += unsignedIterators
        val required = runtimeFunctions.filterKeys { intrinsic ->
            when (intrinsic) {
                LuaRuntimeIntrinsic.ENUM_ENTRIES, LuaRuntimeIntrinsic.ENUM_ENTRIES_INTRINSIC -> needsEnumEntries
                LuaRuntimeIntrinsic.COROUTINE_FRAME, LuaRuntimeIntrinsic.START_FRAME,
                LuaRuntimeIntrinsic.SUSPENDED, LuaRuntimeIntrinsic.COROUTINE_RESULT,
                LuaRuntimeIntrinsic.GET_CONTINUATION, LuaRuntimeIntrinsic.RETURN_IF_SUSPENDED,
                LuaRuntimeIntrinsic.SUSPEND_UNINTERCEPTED, LuaRuntimeIntrinsic.COROUTINE_CONTEXT -> needsCoroutines
                LuaRuntimeIntrinsic.CREATE_KCLASS -> needsClassReferences || needsTypeOf || needsWhenSubject
                LuaRuntimeIntrinsic.UNSUPPORTED_LOCAL_PROPERTY_ACCESS -> needsLocalPropertyAccess
                LuaRuntimeIntrinsic.THROW_NO_WHEN_BRANCH -> needsWhenSubject
                LuaRuntimeIntrinsic.THROW_NOTHING_VALUE -> needsNothingValue
                in unsignedArrayMembers.values -> unsignedIterators.isNotEmpty() && intrinsic in requiredMembers
                LuaRuntimeIntrinsic.ARRAY_VIEW -> needsArrayView
                in arrayIterators.values -> intrinsic in requiredIterators
                LuaRuntimeIntrinsic.BOX_CHAR, LuaRuntimeIntrinsic.UNBOX_CHAR, LuaRuntimeIntrinsic.CHAR_TO_STRING -> needsChar
                else -> true
            }
        }.values.toMutableList()
        if (annotationArrays.isNotEmpty()) {
            fun retain(name: String, arrays: Collection<IrClassSymbol>) {
                if (arrays.isEmpty()) return
                val id = CallableId(FqName("kotlin.collections"), Name.identifier(name))
                required += finder.findFunctions(id).filter {
                    !it.owner.isExpect && it.owner.parameters.firstOrNull()?.type?.classOrNull in arrays
                }
            }
            retain("contentEquals", annotationArrays)
            retain("contentHashCode", annotationArrays.filter { arrayKinds[it] in unsignedArrayIterators })
        }
        if (!needsTypeOf) return required
        return required + LuaTypeFactory.entries.mapNotNull { finder.findFunctions(luaInternal(it.functionName)).singleOrNull() }
    }

    internal val longProgressions by lazy {
        listOf("LongRange", "LongProgression")
            .map { ClassId.topLevel(FqName("kotlin.ranges.$it")) }
    }

    internal val longConstants by lazy {
        val companion = requireNotNull(builtIns.longClass.owner.companionObject()).symbol
        mapOf(
            requireNotNull(companion.getPropertyGetter("MIN_VALUE")) to Long.MIN_VALUE,
            requireNotNull(companion.getPropertyGetter("MAX_VALUE")) to Long.MAX_VALUE,
        )
    }

    private fun stringConversion(name: String): Lazy<IrSimpleFunctionSymbol?> = lazy {
        finder.findFunctions(CallableId(FqName("kotlin.text"), Name.identifier(name))).singleOrNull {
            it.owner.parameters.singleOrNull()?.type?.classOrNull == builtIns.stringClass
        }
    }

    internal val stringToLong by stringConversion("toLong")
    internal val stringToLongOrNull by stringConversion("toLongOrNull")

    internal val erasedEquals by lazy {
        (setOf(builtIns.anyClass, builtIns.longClass, builtIns.booleanClass) + numberClasses).map { requireNotNull(it.getSimpleFunction("equals")) }
    }
    internal val memberStringPlus by lazy { builtIns.stringClass.getSimpleFunction("plus") }

    // The common expect and the Lua actual can both be visible when linking.
    private fun Iterable<IrSimpleFunctionSymbol>.singleBuiltin(): IrSimpleFunctionSymbol? =
        singleOrNull { !it.owner.isExpect } ?: singleOrNull()

    internal val extensionStringPlus by lazy {
        finder.findFunctions(CallableId(StandardNames.BUILT_INS_PACKAGE_FQ_NAME, OperatorNameConventions.PLUS)).filter {
            it.owner.hasShape(
                extensionReceiver = true, regularParameters = 1,
                parameterTypes = listOf(builtIns.stringType.makeNullable(), builtIns.anyNType),
            )
        }.singleBuiltin()
    }

    internal val nullableToString by lazy {
        finder.findFunctions(CallableId(FqName("kotlin"), OperatorNameConventions.TO_STRING)).filter {
            it.owner.parameters.singleOrNull()?.type?.isNullableAny() == true
        }.singleBuiltin()
    }
    internal val scalarHashCodes by lazy {
        (numberClasses + builtIns.booleanClass + builtIns.stringClass + builtIns.unitClass + builtIns.anyClass).mapTo(mutableSetOf()) {
            requireNotNull(it.getSimpleFunction("hashCode"))
        }
    }
    internal val nullableHashCode by lazy {
        finder.findFunctions(CallableId(FqName("kotlin"), OperatorNameConventions.HASH_CODE)).singleOrNull {
            it.owner.parameters.singleOrNull()?.type?.isNullableAny() == true
        }
    }

    internal val unsignedKinds by lazy {
        LuaUnsignedKind.entries.mapNotNull { kind ->
            finder.findClass(ClassId.topLevel(FqName("kotlin.$kind")))?.let { it to kind }
        }.toMap()
    }

    internal val unsignedDataGetters by lazy {
        unsignedKinds.keys.mapNotNullTo(mutableSetOf()) { it.getPropertyGetter("data") }
    }

    internal val unsignedOperators by lazy {
        unsignedKinds.keys.flatMap { it.functions.toList() }.associateWith {
            // Unsigned floor division and modulo have the same arithmetic as div and rem.
            when (it.owner.name.asString()) {
                "floorDiv" -> OperatorNameConventions.DIV
                "mod" -> OperatorNameConventions.REM
                else -> it.owner.name
            }
        }
    }

    internal val unsignedConstants by lazy {
        buildMap {
            for (type in unsignedKinds.keys) {
                val companion = type.owner.companionObject()?.symbol ?: continue
                companion.getPropertyGetter("MIN_VALUE")?.let { put(it, 0) }
                companion.getPropertyGetter("MAX_VALUE")?.let { put(it, -1) }
            }
        }
    }

    internal val unsignedConversions by lazy {
        OperatorNameConventions.UNSIGNED_CONVERSIONS.flatMap { name ->
            finder.findFunctions(CallableId(FqName("kotlin"), name)).filter {
                val receiver = it.owner.parameters.singleOrNull()?.type?.classOrNull
                receiver == builtIns.longClass || receiver in numberClasses
            }
        }.toSet()
    }

    private fun unsignedArrayFunctions(factory: Boolean): Set<IrSimpleFunctionSymbol> = LuaUnsignedKind.entries.flatMap { kind ->
        val name = if (factory) "${kind.name.lowercase()}ArrayOf" else "${kind}Array"
        finder.findFunctions(CallableId(FqName("kotlin"), Name.identifier(name))).filter {
            it.owner.parameters.size == (if (factory) 1 else 2) && it.owner.returnType.classOrNull in arrayKinds
        }
    }.toSet()

    internal val unsignedArrayInitializers by lazy { unsignedArrayFunctions(factory = false) }

    internal fun numberConversions(number: IrClassSymbol): Map<IrSimpleFunctionSymbol, IrClassSymbol> =
        (numberClasses + builtIns.longClass).associate { target ->
            val conversion = requireNotNull(number.getSimpleFunction("to${target.owner.name}"))
            conversion to target
        }

    internal val longOperators by lazy {
        val types = numberClasses + builtIns.longClass + builtIns.charClass
        types.flatMap { it.functions.toList() }.filter { function ->
            val parameters = function.owner.parameters
            parameters.all { it.type.classOrNull in types } &&
                    (parameters.any { it.type.classOrNull == builtIns.longClass } || function.owner.name == OperatorNameConventions.TO_LONG)
        }.associateWith { it.owner.name }
    }

    internal val arrayKinds by lazy {
        buildMap {
            put(builtIns.arrayClass, LuaArrayKind.GENERIC)
            put(builtIns.booleanArray, LuaArrayKind.BOOLEAN)
            put(builtIns.byteArray, LuaArrayKind.BYTE)
            put(builtIns.shortArray, LuaArrayKind.SHORT)
            put(builtIns.charArray, LuaArrayKind.CHAR)
            put(builtIns.intArray, LuaArrayKind.INT)
            put(builtIns.longArray, LuaArrayKind.LONG)
            put(builtIns.floatArray, LuaArrayKind.FLOAT)
            put(builtIns.doubleArray, LuaArrayKind.DOUBLE)
            for (kind in LuaUnsignedKind.entries) {
                finder.findClass(ClassId.topLevel(FqName("kotlin.${kind}Array")))?.let { put(it, kind.array) }
            }
        }
    }

    fun isSupportedArray(symbol: IrClassSymbol?): Boolean = symbol in arrayKinds

    internal val mutablePropertyClass by lazy { finder.findClass(StandardClassIds.KMutableProperty) }
    internal val mutablePropertyClasses by lazy {
        with(builtIns) { listOf(kMutableProperty0Class, kMutableProperty1Class, kMutableProperty2Class) }
    }
    internal val propertyWrites by lazy {
        mutablePropertyClasses.mapNotNullTo(mutableSetOf()) { it.getSimpleFunction("set") }
    }
    internal val readOnlyPropertyClasses by lazy {
        with(builtIns) { listOf(kProperty0Class, kProperty1Class, kProperty2Class) }
    }
    private val propertyClasses by lazy { mutablePropertyClasses + readOnlyPropertyClasses }
    internal fun isPropertyClass(symbol: IrClassSymbol?): Boolean =
        symbol != null && (symbol == builtIns.kPropertyClass || symbol == mutablePropertyClass || symbol in propertyClasses)

    internal fun isCallableName(symbol: IrSimpleFunctionSymbol): Boolean {
        val function = symbol.owner
        if (function.correspondingPropertySymbol?.owner?.name != StandardNames.NAME) return false
        val type = function.dispatchReceiverParameter?.type ?: return false
        return type.classOrNull == builtIns.kCallableClass || type.isKFunction() || type.isKSuspendFunction() ||
                isPropertyClass(type.classOrNull)
    }
    internal val propertyReads by lazy {
        propertyClasses.flatMapTo(mutableSetOf()) { listOfNotNull(it.getSimpleFunction("get"), it.getSimpleFunction("invoke")) }
    }

    internal fun isUnsignedArrayMember(function: IrSimpleFunction): Boolean =
        arrayKinds[(function.parent as? IrClass)?.symbol] in unsignedArrayIterators

    internal val unsignedArrayMembers = mapOf(
        Name.special("<get-size>") to LuaRuntimeIntrinsic.UNSIGNED_ARRAY_SIZE,
        Name.identifier("isEmpty") to LuaRuntimeIntrinsic.UNSIGNED_ARRAY_IS_EMPTY,
        OperatorNameConventions.CONTAINS to LuaRuntimeIntrinsic.UNSIGNED_ARRAY_CONTAINS,
        Name.identifier("containsAll") to LuaRuntimeIntrinsic.UNSIGNED_ARRAY_CONTAINS_ALL,
    )

    internal val unsignedArrayIterators = mapOf(
        LuaArrayKind.UBYTE to LuaRuntimeIntrinsic.UBYTE_ARRAY_ITERATOR,
        LuaArrayKind.USHORT to LuaRuntimeIntrinsic.USHORT_ARRAY_ITERATOR,
        LuaArrayKind.UINT to LuaRuntimeIntrinsic.UINT_ARRAY_ITERATOR,
        LuaArrayKind.ULONG to LuaRuntimeIntrinsic.ULONG_ARRAY_ITERATOR,
    )

    internal val arrayIterators by lazy {
        fun IrClassSymbol.iteratorSymbol() = requireNotNull(getSimpleFunction("iterator"))
        mapOf(
            builtIns.arrayClass.iteratorSymbol() to LuaRuntimeIntrinsic.ARRAY_ITERATOR,
            builtIns.booleanArray.iteratorSymbol() to LuaRuntimeIntrinsic.BOOLEAN_ARRAY_ITERATOR,
            builtIns.byteArray.iteratorSymbol() to LuaRuntimeIntrinsic.BYTE_ARRAY_ITERATOR,
            builtIns.shortArray.iteratorSymbol() to LuaRuntimeIntrinsic.SHORT_ARRAY_ITERATOR,
            builtIns.charArray.iteratorSymbol() to LuaRuntimeIntrinsic.CHAR_ARRAY_ITERATOR,
            builtIns.intArray.iteratorSymbol() to LuaRuntimeIntrinsic.INT_ARRAY_ITERATOR,
            builtIns.longArray.iteratorSymbol() to LuaRuntimeIntrinsic.LONG_ARRAY_ITERATOR,
            builtIns.floatArray.iteratorSymbol() to LuaRuntimeIntrinsic.FLOAT_ARRAY_ITERATOR,
            builtIns.doubleArray.iteratorSymbol() to LuaRuntimeIntrinsic.DOUBLE_ARRAY_ITERATOR,
        ) + arrayKinds.mapNotNull { [array, kind] -> unsignedArrayIterators[kind]?.let { array.iteratorSymbol() to it } }
    }

    internal val unsignedArrayStorage by lazy {
        arrayKinds.mapNotNull { [array, kind] ->
            if (kind in unsignedArrayIterators) array.getPropertyGetter("storage") else null
        }.toSet()
    }

    internal fun isUnsignedArrayView(call: IrConstructorCall): Boolean =
        arrayKinds[call.type.classOrNull] in unsignedArrayIterators && call.symbol.isBound && call.symbol.owner.isPrimary

    internal val arraySizes by lazy { arrayKinds.keys.mapTo(mutableSetOf()) { requireNotNull(it.getPropertyGetter("size")) } }
    internal val arrayGets by lazy { arrayKinds.keys.mapTo(mutableSetOf()) { requireNotNull(it.getSimpleFunction("get")) } }
    internal val arraySets by lazy { arrayKinds.keys.associateWith { requireNotNull(it.getSimpleFunction("set")) } }

    private val booleanArrayOf by CallableId(FqName("kotlin"), Name.identifier("booleanArrayOf")).functionSymbol()
    private val byteArrayOf by CallableId(FqName("kotlin"), Name.identifier("byteArrayOf")).functionSymbol()
    private val shortArrayOf by CallableId(FqName("kotlin"), Name.identifier("shortArrayOf")).functionSymbol()
    private val charArrayOf by CallableId(FqName("kotlin"), Name.identifier("charArrayOf")).functionSymbol()
    private val intArrayOf by CallableId(FqName("kotlin"), Name.identifier("intArrayOf")).functionSymbol()
    private val longArrayOf by CallableId(FqName("kotlin"), Name.identifier("longArrayOf")).functionSymbol()
    private val floatArrayOf by CallableId(FqName("kotlin"), Name.identifier("floatArrayOf")).functionSymbol()
    private val doubleArrayOf by CallableId(FqName("kotlin"), Name.identifier("doubleArrayOf")).functionSymbol()
    private val builtinArrayFactories by lazy {
        setOf(
            builtIns.arrayOf, booleanArrayOf, byteArrayOf, shortArrayOf, charArrayOf, intArrayOf, longArrayOf, floatArrayOf, doubleArrayOf,
        )
    }
    internal val arrayFactories by lazy { builtinArrayFactories + unsignedArrayFunctions(factory = true) }

    val intrinsicFunctions: Set<IrSimpleFunctionSymbol> by lazy {
        arrayFactories + unsignedArrayInitializers + unsignedConversions + listOfNotNull(builtIns.arrayOfNulls, extensionStringPlus, nullableToString)
    }

    internal val integerWidths = mapOf(builtIns.byteClass to 8, builtIns.shortClass to 16, builtIns.intClass to 32)

    internal val charFromCode by lazy {
        finder.findFunctions(CallableId(StandardNames.BUILT_INS_PACKAGE_FQ_NAME, Name.identifier("Char"))).singleOrNull {
            it.owner.parameters.singleOrNull()?.type?.isInt() == true
        }
    }
    internal val charCode by lazy {
        finder.findProperties(CallableId(StandardNames.BUILT_INS_PACKAGE_FQ_NAME, Name.identifier("code"))).singleOrNull {
            it.owner.getter?.parameters?.singleOrNull()?.type?.classOrNull == builtIns.charClass
        }?.owner?.getter?.symbol
    }
    internal val charOperators by lazy { builtIns.charClass.functions.associateWith { it.owner.name } }

    internal val floatingClasses = setOf(builtIns.floatClass, builtIns.doubleClass)
    internal val numberClasses = integerWidths.keys + floatingClasses

    internal val floatingConstants by lazy {
        buildMap {
            for (type in floatingClasses) {
                val companion = requireNotNull(type.owner.companionObject()).symbol
                fun constant(name: String, value: Double) {
                    put(requireNotNull(companion.getPropertyGetter(name)), value)
                }
                val single = type == builtIns.floatClass
                constant("MIN_VALUE", if (single) Float.MIN_VALUE.toString().toDouble() else Double.MIN_VALUE)
                constant("MAX_VALUE", if (single) Float.MAX_VALUE.toString().toDouble() else Double.MAX_VALUE)
                constant("POSITIVE_INFINITY", Double.POSITIVE_INFINITY)
                constant("NEGATIVE_INFINITY", Double.NEGATIVE_INFINITY)
                constant("NaN", Double.NaN)
            }
        }
    }

    // FIR may widen mixed comparison operands before the backend sees them.
    internal val toFloatingPoint by lazy {
        (numberClasses + builtIns.charClass).flatMap { source ->
            floatingClasses.map { target -> requireNotNull(source.getSimpleFunction("to${target.owner.name}")) }
        }.toSet()
    }

    internal val floatingPredicates by lazy {
        buildMap {
            for (name in listOf("isNaN", "isFinite", "isInfinite")) {
                for (function in finder.findFunctions(CallableId(FqName("kotlin"), Name.identifier(name)))) {
                    if (function.owner.parameters.singleOrNull()?.type?.classOrNull in floatingClasses) put(function, name)
                }
            }
        }
    }

    internal val floatingOperators by lazy {
        numberClasses.flatMap { it.functions.toList() }
            .filter { function ->
                val operands = function.owner.parameters
                operands.all { it.type.classOrNull in numberClasses } && operands.any { it.type.classOrNull in floatingClasses }
            }
            .associateWith { it.owner.name }
    }

    // Like K/JS NumberConversionCallsTransformer, retain the receiver for widening and identity conversions.
    internal val integerConversions by lazy {
        buildMap {
            for ([source, sourceWidth] in integerWidths) {
                for ([target, width] in integerWidths) {
                    put(requireNotNull(source.getSimpleFunction("to${target.owner.name}")), sourceWidth to width)
                }
            }
        }
    }

    private fun intBinaryOperator(name: Name): Lazy<IrSimpleFunctionSymbol> = lazy {
        builtIns.intClass.functions.single {
            it.owner.name == name && it.owner.parameters.size == 2 && it.owner.parameters[1].type.isInt()
        }
    }

    // Select primitive overloads only. A Long or floating-point operand changes the result semantics.
    internal val integerOperators by lazy {
        integerWidths.keys.flatMap { it.functions.toList() }
            .filter { function -> function.owner.parameters.all { it.type.classOrNull in integerWidths } }
            .associateWith { it.owner.name }
    }

    internal val booleanOperators by lazy {
        builtIns.booleanClass.functions.filter {
            it.owner.name in setOf(OperatorNameConventions.AND, OperatorNameConventions.OR, OperatorNameConventions.XOR)
        }.associateWith { it.owner.name }
    }

    internal val booleanCompareTo: IrSimpleFunctionSymbol by lazy {
        builtIns.booleanClass.functions.single { it.owner.name == OperatorNameConventions.COMPARE_TO }
    }

    val intOr: IrSimpleFunctionSymbol by intBinaryOperator(OperatorNameConventions.OR)
    val intShl: IrSimpleFunctionSymbol by intBinaryOperator(OperatorNameConventions.SHL)
    val intShr: IrSimpleFunctionSymbol by intBinaryOperator(OperatorNameConventions.SHR)
    val intUshr: IrSimpleFunctionSymbol by intBinaryOperator(OperatorNameConventions.USHR)
    val intInv: IrSimpleFunctionSymbol by lazy {
        builtIns.intClass.functions.single { it.owner.name == OperatorNameConventions.INV }
    }

    val intInc: IrSimpleFunctionSymbol by lazy {
        builtIns.intClass.functions.single { it.owner.name == OperatorNameConventions.INC }
    }
}
