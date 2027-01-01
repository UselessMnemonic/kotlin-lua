/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.transformers.irToLua

import org.jetbrains.kotlin.backend.common.ir.isPure
import org.jetbrains.kotlin.descriptors.ClassKind
import org.jetbrains.kotlin.descriptors.Modality
import org.jetbrains.kotlin.ir.IrElement
import org.jetbrains.kotlin.ir.IrStatement
import org.jetbrains.kotlin.ir.backend.lua.BackendLuaSymbols
import org.jetbrains.kotlin.ir.backend.lua.LuaStatementOrigin
import org.jetbrains.kotlin.ir.backend.lua.dce.eliminateDeadDeclarations
import org.jetbrains.kotlin.ir.backend.lua.intrinsics.LuaIntrinsics
import org.jetbrains.kotlin.ir.backend.lua.lower.LUA_PROPERTY_INITIALIZER
import org.jetbrains.kotlin.ir.backend.lua.lower.LUA_TEST_MAIN
import org.jetbrains.kotlin.ir.backend.lua.lower.isLuaMain
import org.jetbrains.kotlin.ir.backend.lua.runtime.LuaRuntimeIntrinsic
import org.jetbrains.kotlin.ir.backend.lua.runtime.LuaUnsignedKind
import org.jetbrains.kotlin.ir.backend.lua.runtime.LuaArrayKind
import org.jetbrains.kotlin.ir.backend.lua.runtime.LuaArrayRuntime
import org.jetbrains.kotlin.ir.backend.lua.runtime.LuaBuiltIns
import org.jetbrains.kotlin.ir.backend.lua.runtime.LuaExceptionClass
import org.jetbrains.kotlin.ir.backend.lua.runtime.LuaRuntime
import org.jetbrains.kotlin.ir.customNameInReflection
import org.jetbrains.kotlin.ir.declarations.*
import org.jetbrains.kotlin.ir.expressions.*
import org.jetbrains.kotlin.ir.symbols.IrClassSymbol
import org.jetbrains.kotlin.ir.symbols.IrFieldSymbol
import org.jetbrains.kotlin.ir.symbols.IrLocalDelegatedPropertySymbol
import org.jetbrains.kotlin.ir.symbols.IrPropertySymbol
import org.jetbrains.kotlin.ir.symbols.IrSimpleFunctionSymbol
import org.jetbrains.kotlin.ir.symbols.IrTypeParameterSymbol
import org.jetbrains.kotlin.ir.symbols.IrValueSymbol
import org.jetbrains.kotlin.ir.symbols.UnsafeDuringIrConstructionAPI
import org.jetbrains.kotlin.ir.types.*
import org.jetbrains.kotlin.ir.util.allOverridden
import org.jetbrains.kotlin.ir.util.classId
import org.jetbrains.kotlin.ir.util.companionObject
import org.jetbrains.kotlin.ir.util.constructedClass
import org.jetbrains.kotlin.ir.util.file
import org.jetbrains.kotlin.ir.util.getSimpleFunction
import org.jetbrains.kotlin.ir.util.hasAnnotation
import org.jetbrains.kotlin.ir.util.isElseBranch
import org.jetbrains.kotlin.ir.util.isEnumClass
import org.jetbrains.kotlin.ir.util.constructors
import org.jetbrains.kotlin.ir.util.isEquals
import org.jetbrains.kotlin.ir.util.isFunction
import org.jetbrains.kotlin.ir.util.isSuspendFunction
import org.jetbrains.kotlin.ir.util.isSuspendFunctionOrKFunction
import org.jetbrains.kotlin.ir.util.isFunctionMarker
import org.jetbrains.kotlin.ir.util.isFunctionOrKFunction
import org.jetbrains.kotlin.ir.util.isHashCode
import org.jetbrains.kotlin.ir.util.isImmutable
import org.jetbrains.kotlin.ir.util.isInterface
import org.jetbrains.kotlin.ir.util.isKFunction
import org.jetbrains.kotlin.ir.util.isKSuspendFunction
import org.jetbrains.kotlin.ir.util.isNullConst
import org.jetbrains.kotlin.ir.util.isNullable
import org.jetbrains.kotlin.ir.util.isReal
import org.jetbrains.kotlin.ir.util.isSubclassOf
import org.jetbrains.kotlin.ir.util.isSubtypeOfClass
import org.jetbrains.kotlin.ir.util.isThrowable
import org.jetbrains.kotlin.ir.util.isToString
import org.jetbrains.kotlin.ir.util.kotlinFqName
import org.jetbrains.kotlin.ir.util.resolveFakeOverride
import org.jetbrains.kotlin.ir.visitors.IrVisitorVoid
import org.jetbrains.kotlin.ir.visitors.acceptChildrenVoid
import org.jetbrains.kotlin.lua.ast.*
import org.jetbrains.kotlin.lua.config.LuaNativeType
import org.jetbrains.kotlin.lua.config.LuaTarget
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.name.Name
import org.jetbrains.kotlin.name.SpecialNames
import org.jetbrains.kotlin.name.StandardClassIds
import org.jetbrains.kotlin.util.OperatorNameConventions

class LuaCodegenException(message: String) : Exception(message)

fun generateLuaProgram(
    module: IrModuleFragment,
    dependencies: List<IrModuleFragment>,
    symbols: BackendLuaSymbols,
    target: LuaTarget,
    appendResults: IrSimpleFunctionSymbol?,
    runtimeFunctions: Map<LuaRuntimeIntrinsic, IrSimpleFunctionSymbol>,
    enableArrayRangeChecks: Boolean,
    integerDivisionCheck: Boolean,
    integerWidth: Int?,
    luaLongAsNumber: Boolean,
    luaStrongNumberCheck: Boolean,
    dce: Boolean,
): LuaProgram {
    val transformer = IrModuleToLuaTransformer(
        symbols, target, appendResults, runtimeFunctions, enableArrayRangeChecks, integerDivisionCheck, integerWidth, luaLongAsNumber, luaStrongNumberCheck,
    )
    return transformer.generate(module, dependencies, dce)
}

private val associatedObjectKey = FqName("kotlin.reflect.AssociatedObjectKey")
private const val MAX_LOCALS = 200
private const val WHEN_GROUP_SIZE = 32

@OptIn(UnsafeDuringIrConstructionAPI::class)
private class IrModuleToLuaTransformer(
    private val symbols: BackendLuaSymbols,
    private val target: LuaTarget,
    private val appendResults: IrSimpleFunctionSymbol?,
    private val runtimeFunctions: Map<LuaRuntimeIntrinsic, IrSimpleFunctionSymbol>,
    private val enableArrayRangeChecks: Boolean,
    private val integerDivisionCheck: Boolean,
    private val integerWidth: Int?,
    private val luaLongAsNumber: Boolean,
    private val luaStrongNumberCheck: Boolean,
) {
    private val nativeLong = integerWidth == 64
    private val boxLong = nativeLong && !luaLongAsNumber
    private val stringClass = runtimeFunctions[LuaRuntimeIntrinsic.STRING_LITERAL]?.owner?.returnType?.classOrNull
    // Number, unlike the primitive classes, can also have user-defined subtypes.
    private val numberClass by lazy {
        classes.symbols.singleOrNull { it.owner.classId == StandardClassIds.Number } ?: symbols.builtIns.numberClass
    }
    // Both types admit native Lua scalars and user-defined Kotlin implementations.
    private fun IrClassSymbol?.admitsNativeNumbers(): Boolean =
        this == numberClass || this?.owner?.classId == StandardClassIds.Comparable

    private val numberConversions by lazy { symbols.numberConversions(numberClass) }
    private val runtimeStringPlus by lazy { stringClass?.getSimpleFunction("plus") }
    private val throwableClass = symbols.builtIns.throwableClass
    private val luaFunction = LuaNativeType.FUNCTION.classId
    private val luaTable = LuaNativeType.TABLE.classId
    private val imports = LuaImports()
    private val runtime = LuaRuntime(target)
    private val references = LuaCallableReferences(runtime)
    private val classes = LuaClassGenerator(symbols.builtIns.anyClass, runtime, ::record)
    private val intrinsics = LuaIntrinsics(symbols, target)
    private val arrays = LuaArrayRuntime()
    private val names = mutableMapOf<IrSimpleFunctionSymbol, LuaName>()
    private val defaultProviders = mutableMapOf<IrValueParameter, LuaName>()
    private var liftedLambdaCount = 0
    private val emitted = mutableSetOf<IrSimpleFunctionSymbol>()
    private val visiting = mutableSetOf<IrSimpleFunctionSymbol>()
    private val forwardDeclared = mutableSetOf<IrSimpleFunctionSymbol>()
    private val fileInitializers = LuaFileInitializers(LuaRuntimeIntrinsic.STATIC_INITIALIZATION_FAILURE in runtimeFunctions)
    private val classCache = LuaName("classReferences")
    // A box owns the Lua descriptor, but its Kotlin classifier is the scalar it carries.
    private val boxedClassifiers by lazy {
        buildMap {
            fun bind(factory: LuaRuntimeIntrinsic, classifier: IrClassSymbol) {
                runtimeFunctions[factory]?.owner?.returnType?.classOrNull?.let { put(it, classifier) }
            }
            bind(LuaRuntimeIntrinsic.BOX_CHAR, symbols.builtIns.charClass)
            bind(LuaRuntimeIntrinsic.FROM_BITS, symbols.builtIns.longClass)
            for ([classifier, kind] in symbols.unsignedKinds) bind(kind.box, classifier)
        }
    }
    private val coroutineBindings = LuaBindings()
    private val classFactories = mutableSetOf<IrClassSymbol>()
    private val classReferences = mutableMapOf<IrClassSymbol, LuaIndex>()
    private val stringConstants = mutableMapOf<String, LuaAssignment>()
    private val topLevelStorage = LuaName("topLevelStorage")
    private val topLevelFields = mutableMapOf<IrFieldSymbol, LuaIndex>()
    private val scriptProperties = LuaName("scriptProperties")
    private val scriptTokens = linkedMapOf<IrDeclarationWithName, LuaIndex>()
    private val statements = mutableListOf<LuaStatement>()

    private val definitions = mutableMapOf<IrFile, MutableList<LuaStatement>>()

    private fun record(owner: IrDeclaration, definition: LuaStatement) {
        definitions.getOrPut(owner.file) { mutableListOf() }.add(definition)
    }

    fun generate(module: IrModuleFragment, dependencies: List<IrModuleFragment>, dce: Boolean): LuaProgram {
        val source = module.files.flatMap { file ->
            file.declarations.onEach {
                if (it !is IrSimpleFunction && it !is IrClass && it !is IrProperty) unsupported("declaration in ${file.fileEntry.name}")
            }
        }
        val sourceFunctions = source.filterIsInstance<IrSimpleFunction>().filterNot { it.isExternal }
        val mains = sourceFunctions.filter { it.isLuaMain() }
        val exports = if (mains.isEmpty()) collectLuaExports(source) else null
        if (mains.size != 1 && exports == null) {
            throw LuaCodegenException("Expected a single parameterless fun main() returning Unit")
        }
        val allDeclarations = source + dependencies.flatMap { module -> module.files.flatMap { it.declarations } }
        val declarations = if (dce) {
            eliminateDeadDeclarations(allDeclarations, source, mains, runtimeFunctions.values, appendResults)
        } else allDeclarations
        val [initializers, ordinary] = declarations.filterIsInstance<IrSimpleFunction>().filterNot { it.isExternal }.partition { it.origin == LUA_PROPERTY_INITIALIZER }
        initializers.forEach(fileInitializers::register)
        val classDeclarations = declarations.filterIsInstance<IrClass>().filterNot {
            it.isExternal || LuaNativeType.fromClassId(it.classId) != null
        }
        classes.declareAll(classDeclarations, fileInitializers)
        val functions = ordinary.toMutableList()
        for (property in declarations.filterIsInstance<IrProperty>()) {
            if (property.isExternal) continue
            property.backingField?.let { field ->
                topLevelFields[field.symbol] = LuaIndex(topLevelStorage, LuaIntegerLiteral(topLevelFields.size + 1L))
            }
            property.getter?.let(functions::add)
            property.setter?.let(functions::add)
        }
        functions.forEachIndexed { index, function -> names[function.symbol] = LuaName("f$index") }
        for (function in functions) {
            if (!function.isInline && function.symbol != appendResults && function.symbol !in runtimeFunctions.values) emit(function)
        }
        // Native == goes through the shared __eq dispatcher. Give numeric boxes
        // the same value semantics as an erased Kotlin comparison.
        runtimeFunctions[LuaRuntimeIntrinsic.ERASED_EQUALS]?.let { equality ->
            emit(equality.owner)
            for (factory in LuaUnsignedKind.entries.map { it.box } + LuaRuntimeIntrinsic.FROM_BITS) {
                val box = runtimeFunctions[factory]?.owner?.returnType?.classOrNull ?: continue
                classes.bindEquals(box, names.getValue(equality))
            }
        }
        // Kotlin String.toString returns the same object. Both VMs require native bytes from __tostring.
        runtimeFunctions[LuaRuntimeIntrinsic.NATIVE_STRING]?.let { native ->
            emit(native.owner)
            val klass = requireNotNull(native.owner.parameters.single().type.classOrNull)
            classes.bindNativeString(klass, names.getValue(native))
        }
        statements += classes.generateEnums { klass, entries ->
            FunctionBody(klass.constructors.first(), null).initializeEnum(klass, entries)
        }
        statements += classes.generate(::translateFunction, ::defaultProvider)
        if (fileInitializers.hasHandler) {
            statements += fileInitializers.bindFailureHandler(runtimeFunction(LuaRuntimeIntrinsic.STATIC_INITIALIZATION_FAILURE))
        }
        for (symbol in fileInitializers.symbols) {
            val body = translateFunction(symbol.owner).second
            statements += LuaFunctionAssignment(fileInitializers.target(symbol), emptyList(), body).also { record(symbol.owner, it) }
        }
        val constants = mutableListOf<LuaStatement>()
        for ([symbol, slot] in topLevelFields) {
            val value = symbol.owner.initializer?.expression ?: continue
            constants += LuaIndexAssignment(slot, constant(value as? IrConst ?: unsupported("non-literal constant")))
        }
        // Local delegate references share the throwing accessor, which must be defined before the table captures it.
        for ([property, slot] in scriptTokens) {
            val token = if (property is IrLocalDelegatedProperty) {
                references.localProperty(property, runtimeFunction(LuaRuntimeIntrinsic.UNSUPPORTED_LOCAL_PROPERTY_ACCESS))
            } else runtime.delegateToken(property.name.asString())
            statements += LuaIndexAssignment(slot, token)
        }
        if (references.isNotEmpty()) {
            val equals = runtimeFunctions[LuaRuntimeIntrinsic.ERASED_EQUALS]?.let { names.getValue(it) }
            val hash = runtimeFunctions[LuaRuntimeIntrinsic.ERASED_HASH_CODE]?.let {
                emit(it.owner)
                names.getValue(it)
            }
            statements += references.methods(classes, equals, hash)
        }
        classes.interfaceMethodKey(StandardClassIds.Iterable, OperatorNameConventions.ITERATOR)?.let { key ->
            for ([kind, intrinsic] in symbols.unsignedArrayIterators) {
                val factory = runtimeFunctions[intrinsic] ?: continue
                emit(factory.owner)
                statements += arrays.bindMember(kind, key, names.getValue(factory))
            }
        }
        for ([member, intrinsic] in symbols.unsignedArrayMembers) {
            val function = runtimeFunctions[intrinsic] ?: continue
            val key = classes.interfaceMethodKey(StandardClassIds.Collection, member) ?: continue
            emit(function.owner)
            for (kind in symbols.unsignedArrayIterators.keys) {
                statements += arrays.bindMember(kind, key, names.getValue(function))
            }
        }
        val main = mains.singleOrNull()
        val passScriptArguments = main != null && main.origin == LUA_TEST_MAIN && main.parameters.isNotEmpty()
        val entry = if (main != null) {
            // Both PUC-Lua and Luau pass script arguments as chunk varargs.
            val args = if (passScriptArguments) listOf(LuaTableLiteral(listOf(LuaVararg))) else emptyList()
            LuaBlock(listOf(LuaCallStatement(LuaCall(names.getValue(main.symbol), args))))
        } else {
            generateLuaExports(requireNotNull(exports), classes, { names.getValue(it.symbol) }, ::defaultProvider)
        }
        // The String constructor must be installed before any literal is materialized.
        statements += stringConstants.values
        statements += constants
        val runtimeDeclarations = buildList {
            for (literal in stringConstants.values) add(LuaLocalVariable(literal.name, LuaNilLiteral))
            if (target == LuaTarget.LUA_5_3) addAll(runtime.checkNumericModel(requireNotNull(integerWidth)))
            addAll(imports.declarations())
            addAll(arrays.declarations())
            addAll(runtime.declarations)
            addAll(fileInitializers.declarations())
            if (classReferences.isNotEmpty()) add(LuaLocalVariable(classCache, LuaEmptyTable))
            if (topLevelFields.isNotEmpty()) add(LuaLocalVariable(topLevelStorage, LuaEmptyTable))
            if (scriptTokens.isNotEmpty()) {
                add(LuaLocalVariable(scriptProperties, LuaEmptyTable))
            }
        }
        val setup = runtimeDeclarations + classes.declarations
        val live = if (dce) {
            reachableStatements(setup + statements, entry, stringConstants.values.mapTo(mutableSetOf()) { it.name })
        } else null
        fun List<LuaStatement>.retained(): List<LuaStatement> = if (live == null) this else filter { it in live }

        val modules = (dependencies + module).map { fragment ->
            LuaModule(fragment.name.asString().removeSurrounding("<", ">"), fragment.files.map { file ->
                val name = file.fileEntry.name.substringAfterLast('/').substringAfterLast('\\')
                LuaFile(file.packageFqName.asString(), name, definitions[file].orEmpty().retained())
            })
        }
        return LuaProgram(
            target, setup.retained(), statements.retained(), modules, entry, passScriptArguments, coroutineBindings, integerWidth, luaLongAsNumber, luaStrongNumberCheck,
        )
    }

    // Local functions must be declared before any caller that captures them.
    private fun emit(function: IrSimpleFunction) {
        val symbol = function.symbol
        if (symbol in emitted) return
        if (!visiting.add(symbol)) {
            // A cycle needs one shared local before the first caller captures it.
            if (forwardDeclared.add(symbol)) statements += LuaLocalVariable(names.getValue(symbol), LuaNilLiteral)
            return
        }
        val [parameters, block] = translateFunction(function)
        statements += LuaLocalFunction(names.getValue(symbol), parameters, block, forwardDeclared = symbol in forwardDeclared).also { record(function, it) }
        visiting.remove(symbol)
        emitted.add(symbol)
    }

    private fun translateFunction(
        function: IrFunction,
        body: FunctionBody = FunctionBody(function, null),
        captures: List<LuaName> = emptyList(),
    ): Pair<List<LuaName>, LuaBlock> {
        if (function.typeParameters.any { it.isReified } ||
            !function.returnType.isSupported()
        ) unsupported("function signature of ${function.name}")
        val parameters = mutableListOf<LuaName>()
        if (function is IrConstructor) parameters += body.declare(requireNotNull(function.constructedClass.thisReceiver).symbol)
        for (parameter in function.parameters) {
            if (!parameter.type.isSupported()) {
                unsupported("parameter of ${function.name}")
            }
            val capture = captures.getOrNull(parameter.indexInParameters)
            if (capture == null) parameters += body.declare(parameter.symbol)
            else body.bind(parameter.symbol, capture)
        }
        body.completion?.let(parameters::add)
        val translated = body.translate()
        if (body.parent == null || !boxLong) return parameters to translated
        // FunctionN.invoke passes erased arguments. Bound receivers are already typed.
        val inputs = function.parameters.drop(captures.size).mapIndexedNotNull { index, parameter ->
            if (parameter.type.classOrNull != symbols.builtIns.longClass) return@mapIndexedNotNull null
            LuaAssignment(parameters[index], unboxLong(parameters[index]))
        }
        return parameters to translated.copy(statements = inputs + translated.statements)
    }

    // KL-036. A provider belongs to the declaration introducing the default, even
    // when the final call dispatches to an override. Declare it before translating
    // its body so mutually recursive defaults can refer to it.
    private fun defaultProvider(parameter: IrValueParameter): LuaName {
        defaultProviders[parameter]?.let { return it }
        val name = LuaName("default${defaultProviders.size}")
        defaultProviders[parameter] = name
        statements += LuaLocalVariable(name, LuaNilLiteral)
        val owner = parameter.parent as IrFunction
        val body = FunctionBody(owner, null)
        val inputs = owner.parameters.take(parameter.indexInParameters).map { body.declare(it.symbol) }
        val block = body.translateDefault(requireNotNull(parameter.defaultValue).expression)
        statements += LuaLocalFunction(name, inputs, block, forwardDeclared = true).also { record(owner, it) }
        return name
    }

    private fun IrType.isCallableType(): Boolean =
        isFunctionOrKFunction() || isSuspendFunctionOrKFunction() || isFunctionMarker() || classOrNull?.owner?.classId == luaFunction ||
                classOrNull == symbols.builtIns.kCallableClass || symbols.isPropertyClass(classOrNull)

    private fun IrClass.isNativeBinding(): Boolean =
        isExternal || isCompanion && (parent as? IrClass)?.isExternal == true

    private fun IrType.isSupported(): Boolean {
        if (classOrNull?.owner?.isNativeBinding() == true) return true
        if (classifierOrNull is IrTypeParameterSymbol || isCallableType() || LuaNativeType.fromClassId(classOrNull?.owner?.classId) != null) return true
        if (classOrNull?.owner?.classId in symbols.longProgressions || symbols.isSupportedArray(classOrNull) || classOrNull == throwableClass || isNothing()) return true
        if (this is IrDynamicType || isNullableNothing() || classOrNull in classes.symbols) return true
        val type = makeNotNull()
        return type.isUnit() || type.isAny() || type.isNumber() || type.isLong() || type.classOrNull in symbols.unsignedKinds || type.classOrNull in symbols.numberClasses || type.isBoolean() || type.isChar() || type.isString()
    }

    private data class ArrayIndex(val array: LuaName, val index: LuaName) {
        fun inBounds(arrays: LuaArrayRuntime): LuaExpression = LuaBinaryOperation(
            LuaBinaryOperator.AND,
            LuaBinaryOperation(LuaBinaryOperator.GE, index, LuaIntegerLiteral(0)),
            LuaBinaryOperation(LuaBinaryOperator.LT, index, arrays.length(array)),
        )
    }

    private inner class FunctionBody(
        private val function: IrFunction,
        val parent: FunctionBody?,
        private val captureScope: MutableList<LuaStatement>? = null,
    ) {
        // At the chunk limit, keep the helper in the consuming function's scope.
        private val localRuntime = if (names.size + classes.localCount >= MAX_LOCALS - 1) LuaRuntime(target) else null
        // Only share a proof for the same evaluated array and index. A mutable
        // read receives a fresh temporary, even when its IR symbol is unchanged.
        private val validIndices = mutableListOf<ArrayIndex>()
        var capturesOuterValue = false
            private set
        private val locals = mutableMapOf<IrValueSymbol, LuaName>()
        private var protectedRegion: ProtectedRegion? = null
        private val exceptions = LuaExceptionTranslator(::freshName)
        private val coroutineRegions = LuaCoroutineRegions(::freshName)
        private val loops = LuaLoopTranslator(
            function, ::freshName, symbols.builtIns.arrayOf.takeIf { target == LuaTarget.LUAU },
        )
        private var nextId = 0

        // Nested parameters must never shadow a captured binding. Allocate names
        // from the outermost body and let Lua close over its lexical locals.
        private fun freshName(): LuaName = parent?.freshName() ?: LuaName("v${nextId++}")

        val completion = if (function is IrSimpleFunction && function.isSuspend) freshName() else null
        private val frame by lazy { freshName() }
        private val points = linkedMapOf<LuaLocalVariable, LuaStatement?>()

        private fun lowerSuspensions(body: LuaBlock): LuaBlock {
            val caller = completion ?: return body
            val result = body.returnStatement ?: LuaReturn(unitValue())
            if (points.isEmpty() && coroutineRegions.isEmpty()) return LuaBlock(listOf(LuaLocalVariable(frame, caller)) + body.statements, result)
            // The caller already owns completion when a suspend call is returned directly.
            val last = body.statements.lastOrNull() as? LuaLocalVariable
            if (last != null && coroutineRegions.isEmpty() && points.keys.singleOrNull() === last && result.value == last.name) {
                return LuaBlock(listOf(LuaLocalVariable(frame, caller)) + body.statements.dropLast(1), LuaReturn(last.initializer))
            }
            val helpers = object : LuaCoroutineHelpers {
                override fun frame(resume: LuaName) = runtimeCall(LuaRuntimeIntrinsic.COROUTINE_FRAME, listOf(caller, resume))
                override fun suspended() = runtimeCall(LuaRuntimeIntrinsic.SUSPENDED, emptyList())
                override fun result(value: LuaName) = runtimeCall(LuaRuntimeIntrinsic.COROUTINE_RESULT, listOf(value))
                override fun start(frame: LuaName, resume: LuaName) = runtimeCall(LuaRuntimeIntrinsic.START_FRAME, listOf(frame, resume))
                override fun unit() = unitValue()
            }
            return LuaCoroutineStateMachine(frame, points, helpers, coroutineRegions, coroutineBindings).lower(body.copy(returnStatement = result))
        }

        private fun MutableList<LuaStatement>.suspendCall(call: IrCall): LuaName {
            if (completion == null) unsupported("suspend call outside a suspend function")
            val intrinsic = call.symbol == runtimeFunctions[LuaRuntimeIntrinsic.RETURN_IF_SUSPENDED]
            val start = size
            val value = if (intrinsic) {
                ordinaryArgument(requireNotNull(call.arguments.single()))
            } else {
                val invocation = when {
                    call.isExternalBinding() -> externalCall(call) as? LuaCall ?: unsupported("external suspend property")
                    call.isFunctionInvoke() -> invokeFunction(call)
                    else -> classCall(call) ?: functionCall(call, names[call.symbol] ?: unsupported("suspend call to ${call.symbol.owner.name}"))
                }
                invocation.copy(arguments = invocation.arguments + frame)
            }
            val point = LuaLocalVariable(freshName(), value)
            points[point] = if (intrinsic) getOrNull(start) else null
            add(point)
            return point.name
        }

        fun bind(symbol: IrValueSymbol, name: LuaName) {
            locals[symbol] = name
        }

        fun declare(symbol: IrValueSymbol): LuaName = freshName().also { locals[symbol] = it }

        private fun valueName(symbol: IrValueSymbol): LuaName {
            locals[symbol]?.let { return it }
            capturesOuterValue = true
            return parent?.valueName(symbol) ?: unsupported("unbound local")
        }

        // Follow the same receiver chain as InnerClassesMemberBodyLowering. In a
        // constructor (including its default arguments) the first link is a parameter.
        private fun readValue(symbol: IrValueSymbol, output: MutableList<LuaStatement>): LuaName {
            locals[symbol]?.let { return it }
            if (parent != null) {
                capturesOuterValue = true
                val source = parent.readValue(symbol, output)
                // A split loop reuses spill slots. Capture this iteration's value or
                // shared-variable box in a lexical local before creating the closure.
                if (captureScope != null && symbol.owner.isImmutable) {
                    val snapshot = freshName()
                    captureScope += LuaLocalVariable(snapshot, source)
                    locals[symbol] = snapshot
                    return snapshot
                }
                return source
            }
            val target = symbol.owner.parent as? IrClass ?: unsupported("unbound local")
            var klass = function.parent as? IrClass ?: unsupported("unbound receiver")
            val receiver = function.dispatchReceiverParameter ?: unsupported("missing dispatch receiver")
            var self = valueName(receiver.symbol)
            if (function is IrConstructor) klass = klass.parent as? IrClass ?: unsupported("unbound outer receiver")
            while (klass != target) {
                if (!klass.isInner) unsupported("unrelated outer receiver")
                self = output.temporary(LuaIndex(self, classes.outerField(klass)))
                klass = klass.parent as IrClass
            }
            return self
        }

        fun translateDefault(value: IrExpression): LuaBlock {
            val output = mutableListOf<LuaStatement>()
            val result = output.ordinaryArgument(value)
            return LuaBlock(localRuntime?.declarations.orEmpty() + output, LuaReturn(result))
        }

        private fun MutableList<LuaStatement>.objectValue(value: IrGetObjectValue): LuaExpression {
            val klass = value.symbol.owner
            val parent = klass.parent
            if (klass.isNativeBinding()) {
                val binding = if (klass.isCompanion && parent is IrClass) parent else klass
                return externalSlot(binding, null)
            }
            if (klass.isCompanion && parent is IrClass) {
                if (parent.isEnumClass) add(LuaCallStatement(classes.enumValues(parent)))
                fileInitializers.guard(parent)?.let {
                    if (!parent.isEnumClass) add(LuaCallStatement(it))
                    // During initialization, reads before the companion declaration must
                    // observe the current slot without forcing construction out of order.
                    return classes.objectInstance(klass)
                }
            }
            return classes.objectValue(value.symbol)
        }

        fun initializeEnum(klass: IrClass, entries: LuaName): LuaBlock {
            val body = classInitializers(klass, dependenciesOnly = true).toMutableList()
            for ([ordinal, entry] in klass.declarations.filterIsInstance<IrEnumEntry>().withIndex()) {
                val statements = mutableListOf<LuaStatement>()
                val expression = requireNotNull(entry.initializerExpression).expression
                val initializer = if (expression is IrBlock) statements.blockResult(expression) else expression
                val call = initializer as? IrEnumConstructorCall ?: unsupported("initializer of ${entry.name}")
                val args = statements.arguments(call.arguments, call.symbol.owner.parameters)
                val self = statements.temporary(classes.allocate(call.symbol.owner.constructedClass))
                val name = LuaStringLiteral(entry.name.asString().encodeToByteArray())
                statements += LuaIndexAssignment(LuaIndex(self, classes.enumName), stringFromBytes(name))
                statements += LuaIndexAssignment(LuaIndex(entries, name), self)
                statements += LuaIndexAssignment(LuaIndex(self, classes.enumOrdinal), LuaIntegerLiteral(ordinal.toLong()))
                statements += LuaIndexAssignment(LuaIndex(entries, classes.entryIndex(entry)), self)
                val init = statements.temporary(classes.initializer(call.symbol))
                statements += LuaCallStatement(LuaCall(init, listOf(self) + args))
                body += LuaDo(LuaBlock(statements))
            }
            val guard = fileInitializers.guard(klass) ?: klass.companionObject()?.let { classes.objectValue(it.symbol) }
            if (guard != null) body += LuaCallStatement(guard)
            return LuaBlock(localRuntime?.declarations.orEmpty() + body)
        }

        // A caller through FunctionN.invoke or a wider overridden return type can observe Unit.
        private val returnsErasedUnit = function.returnType.isUnit() && LuaRuntimeIntrinsic.UNIT_VALUE in runtimeFunctions &&
                (parent != null || function is IrSimpleFunction && function.allOverridden().any { !it.returnType.isUnit() })

        fun translate(): LuaBlock {
            val body = function.body as? IrBlockBody ?: unsupported("body of ${function.name}")
            val translated = lowerSuspensions(block(body.statements))
            if (returnsErasedUnit && translated.returnStatement == null) {
                return LuaBlock(localRuntime?.declarations.orEmpty() + translated.statements, LuaReturn(unitValue()))
            }
            if (function is IrConstructor && function.constructedClass.isInner && body.statements.any { it is IrInstanceInitializerCall }) {
                val klass = function.constructedClass
                val self = valueName(requireNotNull(klass.thisReceiver).symbol)
                val outer = valueName(requireNotNull(function.dispatchReceiverParameter).symbol)
                val store = LuaIndexAssignment(LuaIndex(self, classes.outerField(klass)), outer)
                return translated.copy(statements = localRuntime?.declarations.orEmpty() + store + translated.statements)
            }
            val klass = when {
                function is IrConstructor -> function.constructedClass
                function.origin == LUA_PROPERTY_INITIALIZER -> function.parent as? IrClass
                else -> null
            }
            val initialize = if (klass == null || klass.isEnumClass) emptyList()
            else classInitializers(klass, dependenciesOnly = function.origin == LUA_PROPERTY_INITIALIZER)
            val declarations = localRuntime?.declarations.orEmpty()
            if (initialize.isEmpty() && declarations.isEmpty()) return translated
            return translated.copy(statements = initialize + declarations + translated.statements)
        }

        // Like WebStaticInitializersDeclarationLowering, initialize the superclass before
        // default-bearing interfaces. A companion constructor runs its owner's dependencies
        // inside the existing first-access guard, including when no instance is constructed.
        private fun classInitializers(klass: IrClass, dependenciesOnly: Boolean = false): List<LuaStatement> = buildList {
            val visited = mutableSetOf<IrClass>()
            fun initialize(companion: IrClass) {
                add(LuaCallStatement(classes.objectValue(companion.symbol)))
            }
            fun dependencies(owner: IrClass) {
                val [interfaces, superclasses] = owner.superTypes.mapNotNull { it.classOrNull?.owner }.partition { it.isInterface }
                for (parent in superclasses + interfaces) {
                    if (!visited.add(parent) || parent.symbol !in classes.symbols) continue
                    val companion = parent.companionObject()
                    // A superclass with a companion guards its own dependencies. Interfaces
                    // without default members may still inherit one from a parent interface.
                    val guard = fileInitializers.guard(parent)
                    if (parent.isInterface && parent.declarations.none { it.isNonAbstractInstanceMember() }) {
                        dependencies(parent)
                    } else if (guard != null) {
                        add(LuaCallStatement(guard))
                    } else if (companion == null) {
                        dependencies(parent)
                    } else {
                        initialize(companion)
                    }
                }
            }
            if (dependenciesOnly) {
                dependencies(klass)
                return@buildList
            }
            fileInitializers.guard(klass)?.let {
                add(LuaCallStatement(it))
                return@buildList
            }
            if (klass.isCompanion) dependencies(klass.parent as IrClass)
            klass.companionObject()?.let(::initialize) ?: dependencies(klass)
        }

        private fun IrDeclaration.isNonAbstractInstanceMember(): Boolean = when (this) {
            is IrSimpleFunction -> isReal && modality != Modality.ABSTRACT && dispatchReceiverParameter != null
            is IrProperty -> isReal && modality != Modality.ABSTRACT && (getter ?: setter)?.dispatchReceiverParameter != null
            else -> false
        }

        private fun block(statements: List<IrStatement>): LuaBlock {
            val output = mutableListOf<LuaStatement>()
            var index = 0
            while (index < statements.size) {
                val statement = statements[index++]
                if (statement is IrVariable && statement.name == SpecialNames.DESTRUCT && statement.type is IrDynamicType) {
                    index = output.destructure(statement, statements, index)
                    continue
                }
                if (statement !is IrReturn) {
                    val start = output.size
                    output.statement(statement)
                    if (output.lastOrNull() == LuaBreak) break
                    // Preserve lexical block scopes, including inlined bodies. Transparent composites
                    // can introduce names used later, so only scope the complete for-loop form.
                    val scoped = statement is IrCall && output.lastOrNull() is LuaCallStatement ||
                            statement is IrBlock || statement is IrContainerExpression && statement.origin == IrStatementOrigin.FOR_LOOP
                    if (scoped) output.scopeTemporaries(start)
                    continue
                }
                if (statement.returnTargetSymbol != function.symbol) unsupported("non-local return")
                val value = if (function.returnType.isUnit()) {
                    output.statement(statement.value)
                    if (output.lastOrNull() == LuaBreak) break
                    output.returnFromFunction(null)
                } else if (function.returnType is IrDynamicType) {
                    return output.consumeResults(statement.value) { returnFromFunction(it) }
                } else {
                    output.returnFromFunction(output.expression(statement.value))
                }
                return LuaBlock(output, value)
            }
            return LuaBlock(output)
        }

        // FIR emits a synthetic <destruct> variable followed by componentN calls.
        // Match its symbol so explicit calls on a user variable remain ordinary calls.
        private fun MutableList<LuaStatement>.destructure(source: IrVariable, statements: List<IrStatement>, start: Int): Int {
            val names = mutableListOf<LuaName>()
            val next = componentNames(source, statements, start, names)
            for (name in names) add(LuaLocalVariable(name, LuaNilLiteral))
            consumeResults(source.initializer ?: unsupported("missing destructuring initializer")) {
                add(LuaMultipleAssignment(names, it))
                null
            }
            return next
        }

        private fun componentNames(
            source: IrVariable, statements: List<IrStatement>, start: Int, names: MutableList<LuaName>,
        ): Int {
            var next = start
            while (next < statements.size) {
                val variable = statements[next] as? IrVariable
                val call = variable?.initializer as? IrDynamicOperatorExpression
                val member = call?.receiver as? IrDynamicMemberExpression
                if (variable == null || member == null || (member.receiver as? IrGetValue)?.symbol != source.symbol) {
                    break
                }
                val index = member.memberName.removePrefix("component").toIntOrNull()
                    ?: unsupported("dynamic destructuring component")
                while (names.size < index - 1) names += freshName()
                names += declare(variable.symbol)
                next++
            }
            if (names.isEmpty()) names += freshName()
            return next
        }

        private inline fun withValidIndex(proof: ArrayIndex?, body: () -> LuaBlock): LuaBlock {
            if (!enableArrayRangeChecks || proof == null) return body()
            validIndices += proof
            val result = body()
            validIndices.removeAt(validIndices.lastIndex)
            return result
        }

        // Otherwise keep the FIR-to-IR iterator variable and while (hasNext()) loop.
        // In particular, a null result from next() is an ordinary Kotlin element.
        private fun IrExpression.hasSpecializedLoop(loop: IrWhileLoop): Boolean =
            type is IrDynamicType || type.isString() || symbols.isSupportedArray(type.classOrNull) ||
                    type.classOrNull?.owner?.classId in symbols.longProgressions ||
                    this is IrCall && (isDirectIntProgression() || isArrayExtension("withIndex") && loop.hasIndexedComponents())

        // Materialized IndexedValues and name-based destructuring use the ordinary iterator.
        private fun IrWhileLoop.hasIndexedComponents(): Boolean {
            val statements = body.asBodyStatements()
            val element = statements.firstOrNull() as? IrVariable ?: return false
            val first = statements.getOrNull(1) as? IrVariable ?: return false
            return element.name == SpecialNames.DESTRUCT && first.indexedComponent(element) != null
        }

        private fun IrVariable.indexedComponent(element: IrVariable): Int? {
            // IndexedValue.component2 returns a type parameter. Replace the entire read, including unboxing.
            val value = initializer
            val call = if (value is IrComposite && value.origin == LuaStatementOrigin.UNBOX_SCALAR) {
                value.statements.single() as? IrCall
            } else value as? IrCall
            if ((call?.dispatchReceiver as? IrGetValue)?.symbol != element.symbol) return null
            return (call.origin as? IrStatementOrigin.COMPONENT_N)?.index
        }

        // A step or reversal of a stored progression must use its actual first, last and step.
        private fun IrCall.isDirectIntProgression(): Boolean = when (progressionOperation(long = false)) {
            ProgressionOperation.STEP, ProgressionOperation.REVERSED -> (arguments[0] as? IrCall)?.isDirectIntProgression() == true
            null -> isArrayExtension("<get-indices>") || isTextIndices()
            else -> true
        }

        private fun MutableList<LuaStatement>.forLoop(loop: IrWhileLoop, source: IrExpression) {
            val statements = loop.body.asBodyStatements()
            val element = statements.firstOrNull() as? IrVariable ?: unsupported("loop binding")
            if (symbols.isSupportedArray(source.type.classOrNull)) {
                arrayLoop(loop, source, element, statements, indexed = false)
                return
            }
            if (source is IrCall && source.isArrayExtension("withIndex")) {
                arrayLoop(loop, requireNotNull(source.arguments.single()), element, statements, indexed = true)
                return
            }
            val names = mutableListOf<LuaName>()
            // Only native generic-for binds multiple results. Typed loops retain their componentN calls.
            val start = if (source.type is IrDynamicType && element.name == SpecialNames.DESTRUCT) {
                componentNames(element, statements, 1, names)
            } else {
                names += declare(element.symbol)
                1
            }
            val body = statements.drop(start)
            val userStatements = body.singleOrNull()?.asBodyStatements() ?: body
            if (source.type.isString()) {
                val text = receiver(source)
                val index = freshName()
                val length = runtimeCall(LuaRuntimeIntrinsic.CHAR_SEQUENCE_LENGTH, listOf(text))
                val last = LuaBinaryOperation(LuaBinaryOperator.SUB, length, LuaIntegerLiteral(1))
                val read = runtimeCall(LuaRuntimeIntrinsic.STRING_CHAR_AT, listOf(text, index))
                val binding = LuaLocalVariable(names.single(), read)
                loops.translateFor(loop, this, { block(userStatements) }) {
                    LuaNumericFor(index, LuaIntegerLiteral(0), last, null, it.copy(statements = listOf(binding) + it.statements))
                }
                return
            }
            if (source.type is IrDynamicType) {
                consumeResults(source) { iterator ->
                    loops.translateFor(loop, this, { block(userStatements) }) { LuaGenericFor(names, iterator, it) }
                    null
                }
                return
            }

            if (source.type.classOrNull?.owner?.classId in symbols.longProgressions) {
                val range = receiver(source)
                val current = temporary(runtimeCall(LuaRuntimeIntrinsic.START, listOf(range)))
                val index = names.single()
                loops.translateFor(loop, this, { block(userStatements) }) { body ->
                    // Bind a fresh value for captured iterations. Advance before entering
                    // user code so every continue path shares the same update.
                    val bind = LuaLocalVariable(index, current)
                    val advance = LuaAssignment(current, runtimeCall(LuaRuntimeIntrinsic.NEXT, listOf(range, current)))
                    LuaWhile(
                        LuaBinaryOperation(LuaBinaryOperator.NEQ, current, LuaNilLiteral),
                        body.copy(statements = listOf(bind, advance) + body.statements),
                    )
                }
                return
            }
            val progression = intProgression(source)
            val index = names.single()
            val proof = progression.indexedArray?.let { ArrayIndex(it, index) }
            loops.translateFor(loop, this, { withValidIndex(proof) { block(userStatements) } }) {
                progression.loop(index, it)
            }
        }

        // Match the common ArrayIndicesHandler and WithIndexHandler before lowering to a while loop.
        private fun IrCall.isArrayExtension(name: String): Boolean =
            symbols.isSupportedArray(symbol.owner.parameters.singleOrNull()?.type?.classOrNull) &&
                    symbol.owner.kotlinFqName.asString() == "kotlin.collections.$name"

        private fun IrCall.isArrayMove(): Boolean {
            val callee = symbol.owner
            val parameters = callee.parameters
            return parameters.size == 5 && parameters.first().type is IrDynamicType && parameters.last().type is IrDynamicType &&
                    (1..3).all { parameters[it].type.isInt() } && callee.returnType.isUnit() &&
                    callee.kotlinFqName.asString() == "kotlin.collections.moveArrayElements"
        }

        private fun IrCall.isTextIndices(): Boolean =
            symbol.owner.parameters.singleOrNull()?.type?.classOrNull?.owner?.classId == StandardClassIds.CharSequence &&
                    symbol.owner.kotlinFqName.asString() == "kotlin.text.<get-indices>"

        private fun MutableList<LuaStatement>.textLength(range: IrCall): LuaName =
            temporary(runtimeCall(LuaRuntimeIntrinsic.CHAR_SEQUENCE_LENGTH, listOf(receiver(range.arguments.single()))))

        private fun MutableList<LuaStatement>.arrayLoop(
            loop: IrWhileLoop,
            source: IrExpression,
            element: IrVariable,
            statements: List<IrStatement>,
            indexed: Boolean,
        ) {
            val array = receiver(source)
            val slot = freshName()
            val item = if (loops.canUseIpairs(source)) freshName() else null
            val one = LuaIntegerLiteral(1)
            // Indexed traversal bypasses next(). Adapt between the array's storage
            // representation and the declared loop variable, including upcasts to Any.
            val kind = source.type.arrayKind()
            fun read(type: IrType): LuaExpression {
                val value = item ?: arrays.slot(array, slot)
                if (kind != LuaArrayKind.GENERIC) {
                    if (kind == LuaArrayKind.CHAR && type.classOrNull != symbols.builtIns.charClass) {
                        return runtimeCall(LuaRuntimeIntrinsic.BOX_CHAR, listOf(value))
                    }
                    if (kind == LuaArrayKind.LONG && boxLong && type.classOrNull != symbols.builtIns.longClass) return boxLong(value)
                    val unsigned = LuaUnsignedKind.entries.firstOrNull { it.array == kind }
                    return if (unsigned != null && symbols.unsignedKinds[type.classOrNull] != unsigned) {
                        runtimeCall(unsigned.box, listOf(value))
                    } else value
                }
                if (boxLong && type.classOrNull == symbols.builtIns.longClass) return unboxLong(value)
                val unbox = if (type.classOrNull == symbols.builtIns.charClass) LuaRuntimeIntrinsic.UNBOX_CHAR else symbols.unsignedKinds[type.classOrNull]?.unbox
                return if (unbox == null) value else runtimeCall(unbox, listOf(value))
            }
            val bindings = mutableListOf<LuaStatement>()
            var proof: ArrayIndex? = null
            var start = 1
            if (indexed) {
                // As in ForLoopsLowering, consume only synthetic component calls on this loop element.
                while (start < statements.size) {
                    val variable = statements[start] as? IrVariable ?: break
                    val component = variable.indexedComponent(element) ?: break
                    val value = when (component) {
                        1 -> LuaBinaryOperation(LuaBinaryOperator.SUB, slot, one)
                        2 -> read(variable.type)
                        else -> unsupported("IndexedValue component")
                    }
                    val name = declare(variable.symbol)
                    if (component == 1) proof = ArrayIndex(array, name)
                    bindings += LuaLocalVariable(name, value)
                    start++
                }
            } else {
                bindings += LuaLocalVariable(declare(element.symbol), read(element.type))
            }
            val body = statements.drop(start)
            val userStatements = body.singleOrNull()?.asBodyStatements() ?: body
            loops.translateFor(loop, this, { withValidIndex(proof) { block(userStatements) } }) {
                val loopBody = it.copy(statements = bindings + it.statements)
                if (item != null) {
                    LuaGenericFor(listOf(slot, item), LuaCall(LuaName("ipairs"), listOf(array)), loopBody)
                } else {
                    LuaNumericFor(slot, one, arrays.length(array), null, loopBody)
                }
            }
        }

        private fun MutableList<LuaStatement>.intProgression(source: IrExpression, nested: Boolean = false): LuaIntProgression {
            val range = source as? IrCall ?: unsupported("for-loop source")
            if (range.isTextIndices()) {
                val last = LuaBinaryOperation(LuaBinaryOperator.SUB, textLength(range), LuaIntegerLiteral(1))
                return LuaIntProgression(LuaIntegerLiteral(0), last, descending = false)
            }
            if (range.isArrayExtension("<get-indices>")) {
                val array = receiver(range.arguments.single())
                val last = LuaBinaryOperation(LuaBinaryOperator.SUB, arrays.length(array), LuaIntegerLiteral(1))
                return LuaIntProgression(LuaIntegerLiteral(0), last, descending = false, indexedArray = array)
            }
            val operation = range.progressionOperation(long = false) ?: unsupported("for-loop range")
            if (operation == ProgressionOperation.REVERSED || operation == ProgressionOperation.STEP) {
                val receiver = intProgression(requireNotNull(range.arguments[0]), nested = true)
                if (operation == ProgressionOperation.REVERSED) {
                    return receiver.copy(first = receiver.last, last = receiver.first, descending = !receiver.descending)
                }
                val argument = requireNotNull(range.arguments[1])
                val stride = (argument as? IrConst)?.value as? Int
                val magnitude = if (stride != null && stride > 0) LuaIntegerLiteral(stride.toLong()) else {
                    // Validate each step before evaluating the next, even when the range is empty.
                    val value = temporary(expression(argument))
                    val message = LuaBinaryOperation(
                        LuaBinaryOperator.CONCAT, LuaStringLiteral("Step must be positive, was: ".encodeToByteArray()),
                        LuaBinaryOperation(LuaBinaryOperator.CONCAT, value, LuaStringLiteral(".".encodeToByteArray())),
                    )
                    failIf(LuaBinaryOperation(LuaBinaryOperator.LE, value, LuaIntegerLiteral(0)), LuaExceptionClass.ILLEGAL_ARGUMENT, message)
                    value
                }
                val result = receiver.copy(magnitude = magnitude)
                return if (nested && stride != 1) result.copy(last = temporary(result.alignedLast())) else result
            }

            // A nonnegative constant start and the exclusive size describe a
            // subset of array.indices. Use the receiver evaluated for this bound.
            if (operation == ProgressionOperation.OPEN_END) {
                val first = (range.arguments[0] as? IrConst)?.value as? Int
                val end = range.arguments[1] as? IrCall
                if (first != null && first >= 0 && end != null && end.symbol in symbols.arraySizes) {
                    val array = receiver(end.dispatchReceiver)
                    val last = LuaBinaryOperation(LuaBinaryOperator.SUB, arrays.length(array), LuaIntegerLiteral(1))
                    return LuaIntProgression(LuaIntegerLiteral(first.toLong()), last, descending = false, indexedArray = array)
                }
            }

            // Capture in source order before reversing or reusing either bound.
            val bounds = if (nested) range.arguments.map { bound ->
                val value = expression(requireNotNull(bound))
                if (bound is IrConst) value else temporary(value)
            } else arguments(range.arguments)
            // Keep MIN_VALUE - 1 outside Kotlin Int arithmetic so the open range stays empty.
            val last = if (operation == ProgressionOperation.OPEN_END) {
                LuaBinaryOperation(LuaBinaryOperator.SUB, bounds[1], LuaIntegerLiteral(1))
            } else bounds[1]
            return LuaIntProgression(bounds[0], last, operation == ProgressionOperation.DESCENDING)
        }

        // Pass the result consumer down to the selected branch before Lua adjusts its arity.
        private fun MutableList<LuaStatement>.consumeResults(
            value: IrExpression,
            consume: MutableList<LuaStatement>.(LuaExpression) -> LuaReturn?,
        ): LuaBlock {
            if (value is IrWhen && value.type is IrDynamicType) {
                conditional(value, null, consume)
                return LuaBlock(this)
            }
            if (value is IrBlock) {
                return consumeResults(blockResult(value) ?: return LuaBlock(this), consume)
            }
            val result = consume(expression(value))
            return LuaBlock(this, result)
        }

        private fun MutableList<LuaStatement>.statement(statement: IrStatement) {
            when (statement) {
                is IrVariable -> {
                    if (!statement.type.isSupported()) unsupported("local type of ${statement.name}")
                    val source = statement.initializer as? IrGetValue
                    if (source != null && !statement.isVar && source.symbol.owner.isImmutable) {
                        // Inlining can introduce chains of copies. Mutable reads must keep their snapshot.
                        locals[statement.symbol] = readValue(source.symbol, this)
                        return
                    }
                    val initial = statement.initializer?.let { expression(it) } ?: LuaNilLiteral
                    add(LuaLocalVariable(declare(statement.symbol), initial))
                }
                is IrEnumConstructorCall, is IrDelegatingConstructorCall -> {
                    val constructor = statement.symbol.owner as IrConstructor
                    // Enum name and ordinal were supplied before running the constructor.
                    val target = constructor.constructedClass.symbol
                    if (target.owner.classId == StandardClassIds.Enum || target == symbols.builtIns.anyClass) return
                    val klass = (function as IrConstructor).constructedClass
                    val self = locals.getValue(requireNotNull(klass.thisReceiver).symbol)
                    val init = temporary(classes.initializer(constructor.symbol))
                    add(LuaCallStatement(LuaCall(init, listOf(self) + arguments(statement.arguments, constructor.parameters))))
                }
                is IrInstanceInitializerCall -> initialize(statement.classSymbol.owner)
                is IrConstructorCall -> {
                    val value = construct(statement)
                    if (value is LuaCall) add(LuaCallStatement(value))
                }
                is IrGetField -> fieldAccess(statement) // Unit getter: retain receiver evaluation and file initialization.
                is IrSetField -> add(LuaIndexAssignment(fieldAccess(statement), expression(statement.value)))
                is IrSetValue -> add(LuaAssignment(valueName(statement.symbol), expression(statement.value)))
                is IrTypeOperatorCall -> {
                    if (statement.operator == IrTypeOperator.IMPLICIT_COERCION_TO_UNIT) {
                        statement(statement.argument)
                    } else {
                        // An inlined expression may leave a call behind an implicit cast.
                        // Discard its result without discarding the call itself.
                        val value = typeOperator(statement)
                        if (value is LuaCall) add(LuaCallStatement(value))
                    }
                }
                is IrStringConcatenation -> temporary(expression(statement))
                is IrConst, is IrGetValue -> Unit // Discard pure reads and constants used as statements.
                is IrThrow -> add(LuaCallStatement(throwCall(statement)))
                is IrTry -> protectedCall(statement, discard = true)
                is IrLoop -> loops.translate(statement, this, ::block) { expression(it) }
                is IrBreakContinue -> {
                    val exit = loopExit(statement)
                    if (exit.returnStatement != null) add(LuaDo(exit)) else addAll(exit.statements)
                }
                is IrWhen -> conditional(statement, null)
                is IrContainerExpression -> {
                    if (statement.origin == LuaStatementOrigin.ARRAY_INITIALIZATION) {
                        return initializeArray(statement.statements.last() as IrWhileLoop)
                    }
                    val source = statement.forLoopSource()
                    if (source != null) {
                        val loop = statement.statements.last() as? IrWhileLoop ?: unsupported("loop header")
                        if (source.hasSpecializedLoop(loop)) return forLoop(loop, source)
                    }
                    val nested = block(statement.statements)
                    if (nested.returnStatement != null) {
                        add(LuaDo(nested))
                        return
                    }
                    addAll(nested.statements)
                }
                is IrRichFunctionReference, is IrRichPropertyReference -> temporary(expression(statement))
                // A discarded class literal still evaluates its receiver.
                is IrGetClass -> temporary(expression(statement.argument))
                is IrClassReference -> Unit
                is IrGetEnumValue -> add(LuaCallStatement(classes.enumValues(statement.symbol.owner.parent as IrClass)))
                is IrGetObjectValue -> if (!statement.type.isUnit()) {
                    val value = if (function.origin == LUA_PROPERTY_INITIALIZER && statement.symbol.owner.isCompanion &&
                        statement.symbol.owner.parent == function.parent
                    ) classes.objectValue(statement.symbol) else objectValue(statement)
                    if (value is LuaCall) add(LuaCallStatement(value)) else temporary(value)
                }
                is IrDynamicOperatorExpression -> when (statement.operator) {
                    IrDynamicOperator.INVOKE -> add(LuaCallStatement(dynamicCall(statement)))
                    IrDynamicOperator.EQ -> {
                        val target = dynamicIndex(statement.receiver, forWrite = true)
                        val value = statement.arguments.single()
                        val result = if (value is IrConst && value.value == null) LuaNilLiteral else expression(value)
                        add(LuaIndexAssignment(target, result))
                    }
                    else -> {
                        if (statement.operator.isAssignmentOperator) dynamicUpdate(statement)
                        else temporary(dynamicOperation(statement))
                    }
                }
                is IrCall -> {
                    if (statement.symbol.owner.isSuspend) {
                        suspendCall(statement)
                        return
                    }
                    fileInitializers.call(statement.symbol)?.let {
                        val owner = statement.symbol.owner.parent
                        add(LuaCallStatement(if (owner is IrClass && owner.isEnumClass) classes.enumValues(owner) else it))
                        return
                    }
                    if (statement.symbol.owner.origin == IrDeclarationOrigin.ENUM_CLASS_SPECIAL_MEMBER) {
                        enumOperation(statement)
                        return
                    }
                    if (statement.isExternalBinding()) {
                        val property = statement.symbol.owner.correspondingPropertySymbol?.owner
                        if (property?.setter?.symbol == statement.symbol) {
                            val slot = externalSlot(statement) as? LuaIndex ?: unsupported("assignment to a native module")
                            add(LuaIndexAssignment(slot, ordinaryArgument(requireNotNull(statement.arguments.last()))))
                        } else if (property != null) temporary(externalSlot(statement))
                        else {
                            val result = externalCall(statement)
                            if (result is LuaCall) add(LuaCallStatement(result)) else temporary(result)
                        }
                        return
                    }
                    if (statement.isNativeIndexer()) {
                        val slot = nativeIndex(statement)
                        if (statement.symbol.owner.name == OperatorNameConventions.SET) {
                            add(LuaIndexAssignment(slot, ordinaryArgument(requireNotNull(statement.arguments.last()))))
                        } else temporary(slot)
                        return
                    }
                    if (statement.symbol in symbols.propertyWrites) {
                        val property = receiver(statement.dispatchReceiver)
                        val setter = temporary(LuaIndex(property, LuaIntegerLiteral(2)))
                        add(LuaCallStatement(LuaCall(setter, arguments(statement.arguments.drop(1)))))
                        return
                    }
                    if (statement.symbol in numberConversions || statement.symbol == symbols.nullableToString || statement.symbol.owner.isToString()) {
                        // Inlining can leave a discarded conversion with an observable receiver or override.
                        temporary(call(statement))
                        return
                    }
                    if (statement.isFunctionInvoke()) {
                        add(LuaCallStatement(invokeFunction(statement)))
                        return
                    }
                    when (symbols.integerOperators[statement.symbol] ?: symbols.longOperators[statement.symbol] ?: symbols.unsignedOperators[statement.symbol]) {
                        // Even a discarded arithmetic result may contain a throwing operand.
                        OperatorNameConventions.PLUS, OperatorNameConventions.MINUS, OperatorNameConventions.TIMES,
                        OperatorNameConventions.DIV, OperatorNameConventions.REM -> {
                            temporary(call(statement))
                            return
                        }
                    }
                    if (target != LuaTarget.LUA_5_1 && statement.isArrayMove()) {
                        // The stdlib has validated both ranges and translated them to native keys.
                        add(LuaCallStatement(LuaCall(LuaName("move"), arguments(statement.arguments), qualifier = LuaName("table"))))
                        return
                    }
                    when (statement.symbol) {
                        in symbols.arrayIterators -> {
                            add(LuaCallStatement(arrayIterator(statement)))
                            return
                        }
                        in symbols.arraySets.values, in symbols.arrayGets -> {
                            arrayAccess(statement)
                            return
                        }
                        in symbols.arrayFactories, symbols.builtIns.arrayOfNulls, in symbols.arraySizes -> {
                            call(statement)
                            return
                        }
                        symbols.builtIns.checkNotNullSymbol -> {
                            checkedNotNull(statement.arguments.single())
                            return
                        }
                        symbols.throwNoWhenBranchMatchedException -> {
                            add(LuaCallStatement(unmatchedSubject(statement)))
                            return
                        }
                        symbols.builtIns.noWhenBranchMatchedExceptionSymbol -> {
                            add(LuaCallStatement(exceptions.raise(classes.exception(LuaExceptionClass.NO_WHEN_BRANCH_MATCHED))))
                            return
                        }
                        symbols.requireSymbol -> return precondition(statement, LuaExceptionClass.ILLEGAL_ARGUMENT, "Failed requirement.")
                        symbols.checkSymbol -> return precondition(statement, LuaExceptionClass.ILLEGAL_STATE, "Check failed.")
                    }
                    val key = classes.directField(statement.symbol)
                    if (key != null) {
                        val receiver = receiver(statement.dispatchReceiver)
                        if (statement.arguments.size == 2) {
                            add(LuaIndexAssignment(LuaIndex(receiver, key), expression(requireNotNull(statement.arguments[1]))))
                        }
                        return
                    }
                    val invocation = classCall(statement) ?: if (statement.symbol in names) {
                        functionCall(statement, names.getValue(statement.symbol))
                    } else {
                        val callee = intrinsics.statementCallee(statement.symbol)
                        if (callee == null) {
                            // Inlining can leave a value intrinsic (e.g. Long.toInt) in statement
                            // position. Preserve evaluation of its operands and any exceptions.
                            temporary(call(statement))
                            return
                        }
                        val argument = statement.arguments.singleOrNull()
                        val values = arguments(statement.arguments)
                        if (argument == null || argument.type is IrDynamicType) LuaCall(callee, values)
                        else LuaCall(callee, listOf(renderText(values.single(), argument.type, forPrint = true)))
                    }
                    add(LuaCallStatement(invocation))
                }
                else -> unsupported("statement ${statement::class.simpleName}")
            }
        }

        // As in K/JS IrWhen.toJsNode, build the else chain from the last branch.
        // A condition's prerequisite statements belong inside its own branch of the chain.
        private fun MutableList<LuaStatement>.conditional(
            value: IrWhen,
            destination: LuaName?,
            consume: (MutableList<LuaStatement>.(LuaExpression) -> LuaReturn?)? = null,
        ) {
            if (destination != null && !isElseBranch(value.branches.last())) unsupported("conditional without else")
            fun chain(branches: List<IrBranch>, fallback: LuaBlock?) = branches.foldRight(fallback) { branch, otherwise ->
                val result = branch.result
                val output = mutableListOf<LuaStatement>()
                val proof = (branch.condition as? IrCall)?.let { output.arrayMembership(it) }
                val body = withValidIndex(proof) {
                    when {
                        result is IrReturn || result is IrBreakContinue -> block(listOf(result))
                        consume != null -> mutableListOf<LuaStatement>().consumeResults(result, consume)
                        destination == null -> block(result.asBodyStatements())
                        else -> {
                            val statements = mutableListOf<LuaStatement>()
                            val expression = statements.expression(result)
                            statements.add(LuaAssignment(destination, expression))
                            LuaBlock(statements)
                        }
                    }
                }
                if (branch !== value.branches.first() && isElseBranch(branch)) return@foldRight body
                val condition = proof?.inBounds(arrays) ?: output.expression(branch.condition)
                output.add(LuaIf(condition, body, otherwise))
                LuaBlock(output)
            }
            // Lua keeps each condition's locals alive through its nested else block.
            // Bound both the scope of those temporaries and the parser nesting depth.
            if (value.branches.size <= WHEN_GROUP_SIZE) {
                chain(value.branches, null)?.let { addAll(it.statements) }
                return
            }

            val pending = temporary(LuaBooleanLiteral(true))
            val matched = LuaAssignment(pending, LuaBooleanLiteral(false))
            for (group in value.branches.chunked(WHEN_GROUP_SIZE)) {
                val next = LuaBlock(listOf(LuaAssignment(pending, LuaBooleanLiteral(true))))
                val block = requireNotNull(chain(group, next))
                add(LuaIf(pending, LuaBlock(listOf(matched) + block.statements, block.returnStatement)))
            }
        }

        private fun MutableList<LuaStatement>.shortCircuit(
            operator: LuaBinaryOperator, first: IrExpression, second: IrExpression,
        ): LuaExpression {
            val left = expression(first)
            // Keep any temporaries needed by the right operand inside the branch.
            val statements = mutableListOf<LuaStatement>()
            val right = statements.expression(second)
            if (statements.isEmpty()) return LuaBinaryOperation(operator, left, right)

            val result = temporary(left)
            statements.add(LuaAssignment(result, right))
            val condition = if (operator == LuaBinaryOperator.AND) result else LuaUnaryOperation(LuaUnaryOperator.NOT, result)
            add(LuaIf(condition, LuaBlock(statements)))
            return result
        }

        private fun MutableList<LuaStatement>.whenExpression(value: IrWhen): LuaExpression {
            // Only Boolean short-circuit IR can use and/or. A general if may select false.
            val operator = when (value.origin) {
                IrStatementOrigin.ANDAND -> LuaBinaryOperator.AND
                IrStatementOrigin.OROR -> LuaBinaryOperator.OR
                else -> null
            }
            if (operator != null && value.branches.none { it.result is IrBreakContinue || it.result is IrReturn }) {
                val right = value.branches[if (operator == LuaBinaryOperator.AND) 0 else 1].result
                return shortCircuit(operator, value.branches.first().condition, right)
            }
            val result = freshName()
            add(LuaLocalVariable(result, LuaNilLiteral))
            conditional(value, result)
            return result
        }

        private fun MutableList<LuaStatement>.blockResult(value: IrContainerExpression): IrExpression? {
            // An inlined lambda can jump before its syntactic result. Translate
            // the jump as the terminal expression and skip the unreachable tail.
            val jump = value.statements.indexOfFirst { it is IrReturn || it is IrBreakContinue }
            val end = if (jump < 0) value.statements.lastIndex else jump
            val result = value.statements.getOrNull(end) as? IrExpression ?: unsupported("empty block")
            val prefix = block(value.statements.take(end))
            // A nested inline body can also end the enclosing block. Keep the jump
            // terminal in Lua and avoid evaluating the unreachable result.
            if (prefix.statements.lastOrNull() == LuaBreak) {
                add(LuaDo(prefix))
                return null
            }
            addAll(prefix.statements)
            return result
        }

        private fun MutableList<LuaStatement>.throwCall(value: IrThrow): LuaCall {
            // FIR-to-IR adapts dynamic operands to Throwable. KL-038 raises the original payload.
            val operand = value.value
            val payload = if (operand is IrTypeOperatorCall && operand.operator == IrTypeOperator.IMPLICIT_DYNAMIC_CAST &&
                operand.typeOperand.isThrowable()
            ) operand.argument else operand
            return exceptions.raise(expression(payload))
        }

        // A protected operation runs in a different Lua function. Record an exit
        // separately from pcall status and replay it after all cleanup has run.
        private inner class ProtectedRegion {
            val outside = loops.activeLoops()
            val destination = freshName()
            val result = lazy(::freshName)
            val exits = mutableMapOf<IrBreakContinue?, LuaIntegerLiteral>()

            fun exit(output: MutableList<LuaStatement>, jump: IrBreakContinue?): LuaReturn {
                val id = exits.getOrPut(jump) { LuaIntegerLiteral(exits.size.toLong() + 1) }
                output += LuaAssignment(destination, id)
                return LuaReturn()
            }
        }

        private fun MutableList<LuaStatement>.returnFromFunction(value: LuaExpression?): LuaReturn {
            val region = protectedRegion
            if (region == null) {
                if (returnsErasedUnit || completion != null && function.returnType.isUnit()) return LuaReturn(unitValue())
                val erasedResult = completion == null && parent != null && boxLong && function.returnType.classOrNull == symbols.builtIns.longClass
                return LuaReturn(if (erasedResult && value != null) boxLong(value) else value)
            }
            if (value != null) {
                val result = if (function.returnType is IrDynamicType) arrays.packResults(value) else value
                add(LuaAssignment(region.result.value, result))
            }
            return region.exit(this, null)
        }

        private fun loopExit(jump: IrBreakContinue): LuaBlock {
            val output = mutableListOf<LuaStatement>()
            val region = protectedRegion
            if (region != null && jump.loop in region.outside) return LuaBlock(output, region.exit(output, jump))
            loops.jump(jump, output)
            return LuaBlock(output)
        }

        private fun unpackResults(values: LuaName): LuaCall =
            runtime.unpack(values, arrays.length(values))

        private fun IrTry.containsSuspension(): Boolean {
            var found = false
            acceptChildrenVoid(object : IrVisitorVoid() {
                override fun visitElement(element: IrElement) {
                    if (!found && element !is IrFunction) element.acceptChildrenVoid(this)
                }

                override fun visitCall(expression: IrCall) {
                    if (expression.symbol.owner.isSuspend) found = true else visitElement(expression)
                }
            })
            return found
        }

        private fun MutableList<LuaStatement>.protectedCall(value: IrTry, discard: Boolean): LuaExpression {
            val parent = protectedRegion
            val region = ProtectedRegion()
            protectedRegion = region
            val declarations = size
            fun bindCatch(handler: IrCatch, error: LuaName): LuaExpression? {
                val parameter = handler.catchParameter
                locals[parameter.symbol] = error
                return if (parameter.type is IrDynamicType) null else classes.instanceCheck(
                    (localRuntime ?: runtime).isInstance, error, parameter.type.classOrNull ?: unsupported("catch type")
                )
            }
            fun body(branch: IrExpression): LuaBlock =
                if (discard || branch.type.isUnit()) block(branch.asBodyStatements())
                else mutableListOf<LuaStatement>().consumeResults(branch) { LuaReturn(it) }
            fun cleanup(branch: IrExpression) = block(branch.asBodyStatements())
            val call = if (completion != null && value.containsSuspension()) {
                coroutineRegions.translate(value, this, ::bindCatch, ::body, ::cleanup)
            } else {
                exceptions.translate(value, this, ::bindCatch, ::body, ::cleanup)
            }
            protectedRegion = parent
            if (region.exits.isEmpty() && !discard) return call
            if (region.exits.isNotEmpty()) {
                add(declarations, LuaLocalVariable(region.destination, LuaNilLiteral))
                if (region.result.isInitialized()) add(declarations, LuaLocalVariable(region.result.value, LuaNilLiteral))
            }
            val normal = when {
                discard -> {
                    if (call is LuaCall) add(LuaCallStatement(call))
                    LuaNilLiteral
                }
                value.type is IrDynamicType -> unpackResults(temporary(arrays.packResults(call)))
                else -> temporary(call)
            }
            for ([jump, id] in region.exits) {
                val resume = if (jump != null) loopExit(jump) else {
                    val result = when {
                        !region.result.isInitialized() -> null
                        function.returnType is IrDynamicType -> unpackResults(region.result.value)
                        else -> region.result.value
                    }
                    val output = mutableListOf<LuaStatement>()
                    LuaBlock(output, output.returnFromFunction(result))
                }
                add(LuaIf(LuaBinaryOperation(LuaBinaryOperator.EQ, region.destination, id), resume))
            }
            return normal
        }

        // UpgradeCallableReferences supplies adapters with bound receivers before ordinary arguments.
        private fun MutableList<LuaStatement>.adapter(
            function: IrSimpleFunction, captures: List<LuaName>, isLambda: Boolean = false,
        ): LuaName {
            val scope = if (completion != null && loops.activeLoops().isNotEmpty()) this else null
            val adapter = FunctionBody(function, this@FunctionBody, scope)
            val [parameters, body] = translateFunction(function, adapter, captures)
            // Like Kotlin/JS, lift stateless ordinary lambdas. Nested reads and writes
            // pass through each enclosing body, including a lambda that only forwards a capture.
            if (isLambda && !function.isSuspend && captures.isEmpty() && !adapter.capturesOuterValue) {
                val lifted = LuaName("lambda${liftedLambdaCount++}")
                statements += LuaLocalFunction(lifted, parameters, body).also { record(function, it) }
                return lifted
            }
            val result = freshName()
            add(LuaLocalFunction(result, parameters, body))
            return result
        }

        private fun MutableList<LuaStatement>.expression(value: IrExpression): LuaExpression {
            if (value.type.isUnit()) {
                statement(value)
                return unitValue()
            }
            if (value is IrRichPropertyReference && value.origin == IrStatementOrigin.PROPERTY_REFERENCE_FOR_DELEGATE) {
                val declaration = when (val property = value.reflectionTargetSymbol) {
                    is IrPropertySymbol -> {
                        if (property.owner.parent is IrClass) return classes.delegateToken(property)
                        property.owner
                    }
                    is IrLocalDelegatedPropertySymbol -> property.owner
                    else -> unsupported("delegate metadata")
                }
                return scriptTokens.getOrPut(declaration) {
                    LuaIndex(scriptProperties, LuaIntegerLiteral(scriptTokens.size + 1L))
                }
            }
            if (value is IrRichPropertyReference) {
                val property = value.reflectionTargetSymbol as? IrPropertySymbol ?: unsupported("property reference")
                // Both adapters must retain the same receiver, even when evaluating it has side effects.
                val captures = value.boundValues.map { temporary(expression(it)) }
                val getter = adapter(value.getterFunction, captures)
                val setter = value.setterFunction?.let { adapter(it, captures) }
                val receivers = value.getterFunction.parameters.size - captures.size
                return references.property(property, getter, setter, receivers, captures)
            }
            if (value is IrRichFunctionReference && (value.type.isFunctionOrKFunction() || value.type.isSuspendFunctionOrKFunction())) {
                val captures = value.boundValues.map { temporary(expression(it)) }
                val function = adapter(value.invokeFunction, captures, isLambda = value.reflectionTargetSymbol == null)
                val target = value.reflectionTargetSymbol?.owner ?: return function
                val name = (target as? IrSimpleFunction)?.customNameInReflection ?: target.name
                return references.function(value, name.asString(), function, captures)
            }
            if (!value.type.isSupported()) unsupported("expression type ${value.type.classOrNull?.owner?.name ?: value.type}")
            return when (value) {
                is IrComposite -> when (value.origin) {
                    LuaStatementOrigin.BOX_SCALAR, LuaStatementOrigin.UNBOX_SCALAR -> {
                        val box = value.origin == LuaStatementOrigin.BOX_SCALAR
                        val scalar = expression(value.statements.single() as IrExpression)
                        if (value.type.classOrNull == symbols.builtIns.longClass) {
                            return if (box) boxLong(scalar) else unboxLong(scalar)
                        }
                        val conversion = if (value.type.classOrNull == symbols.builtIns.charClass) {
                            if (box) LuaRuntimeIntrinsic.BOX_CHAR else LuaRuntimeIntrinsic.UNBOX_CHAR
                        } else {
                            val kind = symbols.unsignedKinds.getValue(requireNotNull(value.type.classOrNull))
                            if (box) kind.box else kind.unbox
                        }
                        runtimeCall(conversion, listOf(scalar))
                    }
                    LuaStatementOrigin.DYNAMIC_SPREAD -> unsupported("dynamic spread outside an argument list")
                    else -> blockResult(value)?.let { expression(it) } ?: LuaNilLiteral
                }
                is IrStringConcatenation -> concatenate(value.arguments)
                is IrVararg -> packVararg(value.elements, value.type.arrayKind())
                is IrTypeOperatorCall -> typeOperator(value)
                is IrConst -> constant(value)
                is IrGetEnumValue -> {
                    val entry = value.symbol.owner
                    LuaIndex(temporary(classes.enumValues(entry.parent as IrClass)), classes.entryIndex(entry))
                }
                is IrClassReference -> classReference(
                    value.symbol as? IrClassSymbol ?: unsupported("non-reified class reference"), value.classType
                )
                is IrGetClass -> getClass(value)
                is IrGetObjectValue -> objectValue(value)
                is IrConstructorCall -> construct(value)
                is IrGetField -> fieldAccess(value)
                is IrGetValue -> readValue(value.symbol, this)
                is IrReturn, is IrBreakContinue -> {
                    // Like K/JS BlockDecomposerLowering, execute the jump at the point
                    // of evaluation. Lua requires it to end a block. Its value is unreachable.
                    add(LuaDo(block(listOf(value))))
                    LuaNilLiteral
                }
                is IrBlock -> blockResult(value)?.let { expression(it) } ?: LuaNilLiteral
                is IrWhen -> whenExpression(value)
                is IrThrow -> throwCall(value)
                is IrTry -> protectedCall(value, discard = false)
                is IrDynamicMemberExpression -> dynamicIndex(value)
                is IrDynamicOperatorExpression -> when (value.operator) {
                    IrDynamicOperator.ARRAY_ACCESS -> dynamicIndex(value)
                    IrDynamicOperator.INVOKE -> dynamicCall(value)
                    else -> dynamicOperation(value)
                }
                is IrCall -> call(value)
                else -> unsupported("expression ${value::class.simpleName}")
            }
        }

        private fun IrType.arrayKind(): LuaArrayKind = symbols.arrayKinds[classOrNull] ?: unsupported("array type $this")

        private fun MutableList<LuaStatement>.arrayOfElements(call: IrCall): LuaName {
            val argument = call.arguments.single()
            val elements = when (argument) {
                null -> emptyList()
                is IrVararg -> argument.elements
                else -> unsupported("arrayOf argument")
            }
            return packVararg(elements, call.type.arrayKind())
        }

        private fun storedElement(kind: LuaArrayKind, value: LuaExpression): LuaExpression =
            if (kind == LuaArrayKind.FLOAT) LuaCall((localRuntime ?: runtime).roundFloat, listOf(value)) else value

        // Release registers after a statement or an individual vararg store.
        // Coroutine locals are managed by the state machine instead.
        private fun MutableList<LuaStatement>.scopeTemporaries(start: Int) {
            if (completion != null || size <= start + 1) return
            val emitted = subList(start, size)
            if (emitted.none { it is LuaLocalVariable }) return
            val body = LuaBlock(emitted.toList())
            emitted.clear()
            add(LuaDo(body))
        }

        private fun MutableList<LuaStatement>.packVararg(elements: List<IrVarargElement>, kind: LuaArrayKind): LuaName {
            if (elements.any { it is IrSpreadElement }) {
                val buffer = LuaArgumentBuffer(arrays, ::freshName)
                buffer.declare(this)
                for (element in elements) {
                    when (element) {
                        is IrSpreadElement -> appendSpread(buffer, element.expression, kind)
                        is IrExpression -> addAll(buffer.append(storedElement(kind, ordinaryArgument(element))))
                        else -> unsupported("vararg element")
                    }
                }
                addAll(arrays.initialize(buffer.values, buffer.size, kind))
                return buffer.values
            }
            val array = temporary(LuaEmptyTable)
            for ([index, element] in elements.withIndex()) {
                if (element !is IrExpression) unsupported("array spread")
                if (!element.isNullConst()) {
                    val slot = arrays.element(array, LuaIntegerLiteral(index.toLong()))
                    val start = size
                    add(LuaIndexAssignment(slot, storedElement(kind, expression(element))))
                    scopeTemporaries(start)
                }
            }
            addAll(arrays.initialize(array, LuaIntegerLiteral(elements.size.toLong()), kind))
            return array
        }

        private fun MutableList<LuaStatement>.newArray(
            size: LuaName,
            kind: LuaArrayKind = LuaArrayKind.GENERIC,
            zeroFill: Boolean = false,
        ): LuaName {
            failIf(LuaBinaryOperation(LuaBinaryOperator.LT, size, LuaIntegerLiteral(0)), LuaExceptionClass.ILLEGAL_ARGUMENT)
            val zero = if (!zeroFill) null else when (kind) {
                LuaArrayKind.BOOLEAN -> LuaBooleanLiteral(false)
                LuaArrayKind.FLOAT, LuaArrayKind.DOUBLE -> LuaNumberLiteral(0.0)
                LuaArrayKind.LONG, LuaArrayKind.ULONG -> temporary(longConstant(0))
                else -> LuaIntegerLiteral(0)
            }
            // Only dense default initialization can replace the stores. A Kotlin initializer
            // can observe its index and must still run once per element in order.
            val array = if (target == LuaTarget.LUAU && zero != null) {
                temporary(LuaCall(LuaName("create"), listOf(size, zero), qualifier = LuaName("table")))
            } else {
                temporary(LuaEmptyTable)
            }
            addAll(arrays.initialize(array, size, kind))
            if (target != LuaTarget.LUAU && zero != null) {
                val slot = freshName()
                val store = LuaIndexAssignment(arrays.slot(array, slot), zero)
                add(LuaNumericFor(slot, LuaIntegerLiteral(1), size, null, LuaBlock(listOf(store))))
            }
            return array
        }

        // Only LuaArrayConstructorLowering creates this loop. Its fresh array has exactly
        // size slots, so the index translation and bounds check are both redundant.
        private fun MutableList<LuaStatement>.initializeArray(loop: IrWhileLoop) {
            val size = receiver((loop.condition as IrCall).arguments[1])
            val body = loop.body.asBodyStatements()
            val current = body[0] as IrVariable
            val store = body[1] as IrCall
            val array = receiver(store.dispatchReceiver)
            val slot = freshName()
            val one = LuaIntegerLiteral(1)
            loops.translateFor(loop, this, {
                val statements = mutableListOf<LuaStatement>()
                statements += LuaLocalVariable(declare(current.symbol), LuaBinaryOperation(LuaBinaryOperator.SUB, slot, one))
                val value = statements.expression(requireNotNull(store.arguments[2]))
                val kind = requireNotNull(store.dispatchReceiver).type.arrayKind()
                statements += LuaIndexAssignment(arrays.slot(array, slot), storedElement(kind, value))
                LuaBlock(statements)
            }) { LuaNumericFor(slot, one, size, null, it) }
        }

        // Explicit membership is a Kotlin expression even when implicit checks are disabled.
        private fun MutableList<LuaStatement>.arrayMembership(call: IrCall): ArrayIndex? {
            if (call.symbol.owner.name != OperatorNameConventions.CONTAINS || call.arguments.size != 2) return null
            val range = call.dispatchReceiver as? IrCall ?: return null
            if (!range.isArrayExtension("<get-indices>") || call.arguments[1]?.type?.isInt() != true) return null
            return ArrayIndex(receiver(range.arguments.single()), receiver(call.arguments[1]))
        }

        private fun MutableList<LuaStatement>.arrayIterator(call: IrCall): LuaCall =
            runtimeCall(symbols.arrayIterators.getValue(call.symbol), listOf(receiver(call.dispatchReceiver)))

        private fun MutableList<LuaStatement>.arrayAccess(call: IrCall): LuaIndex {
            // A set call evaluates its value before checking the index, even on failure.
            val array = receiver(call.dispatchReceiver)
            val index = receiver(call.arguments[1])
            val value = if (call.symbol in symbols.arraySets.values) receiver(call.arguments[2]) else null
            if (enableArrayRangeChecks) {
                val access = ArrayIndex(array, index)
                if (access !in validIndices) {
                    failIf(LuaUnaryOperation(LuaUnaryOperator.NOT, access.inBounds(arrays)), LuaExceptionClass.INDEX_OUT_OF_BOUNDS)
                }
            }
            val slot = arrays.element(array, index)
            if (value != null) {
                val kind = requireNotNull(call.dispatchReceiver).type.arrayKind()
                add(LuaIndexAssignment(slot, storedElement(kind, value)))
            }
            return slot
        }

        private fun MutableList<LuaStatement>.checkedNotNull(argument: IrExpression?): LuaName {
            val value = receiver(argument)
            failIf(LuaBinaryOperation(LuaBinaryOperator.EQ, value, LuaNilLiteral), LuaExceptionClass.NULL_POINTER)
            return value
        }

        private fun MutableList<LuaStatement>.precondition(call: IrCall, type: LuaExceptionClass, message: String) {
            val condition = expression(requireNotNull(call.arguments.single()))
            failIf(LuaUnaryOperation(LuaUnaryOperator.NOT, condition), type, LuaStringLiteral(message.encodeToByteArray()))
        }

        private fun MutableList<LuaStatement>.failIf(
            condition: LuaExpression,
            type: LuaExceptionClass,
            message: LuaExpression = LuaNilLiteral,
        ) {
            val failure = exceptions.raise(classes.exception(type, if (message === LuaNilLiteral) message else stringFromBytes(message)))
            add(LuaIf(condition, LuaBlock(listOf(LuaCallStatement(failure)))))
        }

        // Like K/JS TypeOperatorLowering, trust the native input at an implicit
        // boundary. Consume one result and adapt only the storage representation.
        private fun MutableList<LuaStatement>.fromDynamic(call: IrTypeOperatorCall): LuaExpression {
            val value = ordinaryArgument(call.argument)
            val type = call.typeOperand
            if (boxLong && type.classOrNull == symbols.builtIns.longClass) return unboxLong(value)
            val kind = symbols.unsignedKinds[type.classOrNull]
            if (kind != null) {
                val saved = temporary(value)
                val unboxed = runtimeCall(kind.unbox, listOf(saved))
                if (kind == LuaUnsignedKind.ULong) return unboxed
                // Implicit imports also accept a native magnitude. Checked casts
                // use the nominal predicate and never take this path.
                val tag = LuaCall(LuaBuiltIns.type, listOf(saved))
                val number = LuaBinaryOperation(LuaBinaryOperator.EQ, tag, LuaStringLiteral("number".encodeToByteArray()))
                val bits = LuaBinaryOperation(LuaBinaryOperator.AND, number, intrinsics.normalizeInt(saved, kind.width))
                return LuaBinaryOperation(LuaBinaryOperator.OR, bits, unboxed)
            }
            if (!type.makeNotNull().isBoolean()) return value
            if (!type.isNullable()) return LuaUnaryOperation(LuaUnaryOperator.NOT, LuaUnaryOperation(LuaUnaryOperator.NOT, value))
            // Nil and false pass through unchanged. All other values select true.
            return LuaBinaryOperation(LuaBinaryOperator.AND, value, LuaBooleanLiteral(true))
        }

        private fun MutableList<LuaStatement>.callableCheck(value: LuaName, type: IrType): LuaExpression {
            val target = type.classOrNull
            val mt = temporary(LuaCall(LuaBuiltIns.getmetatable, listOf(value)))
            val reference = LuaCall(LuaBuiltIns.rawequal, listOf(mt, runtime.callableMT))
            val delegate = LuaCall(LuaBuiltIns.rawequal, listOf(mt, runtime.delegateMT))
            if (target == symbols.builtIns.kCallableClass) return LuaBinaryOperation(LuaBinaryOperator.OR, reference, delegate)

            val receivers = LuaIndex(value, LuaIntegerLiteral(4))
            val mutable = target == symbols.mutablePropertyClass || target in symbols.mutablePropertyClasses
            val family = if (mutable) symbols.mutablePropertyClasses else symbols.readOnlyPropertyClasses
            val count = family.indexOf(target)
            val kind = when {
                type.isKFunction() || type.isKSuspendFunction() -> LuaBinaryOperation(LuaBinaryOperator.EQ, receivers, LuaNilLiteral)
                count >= 0 -> LuaBinaryOperation(LuaBinaryOperator.EQ, receivers, LuaIntegerLiteral(count.toLong()))
                else -> LuaBinaryOperation(LuaBinaryOperator.NEQ, receivers, LuaNilLiteral)
            }
            val result = LuaBinaryOperation(LuaBinaryOperator.AND, reference, kind)
            if (target == symbols.builtIns.kPropertyClass) return LuaBinaryOperation(LuaBinaryOperator.OR, delegate, result)
            if (!mutable) return result
            val writable = LuaBinaryOperation(LuaBinaryOperator.NEQ, LuaIndex(value, LuaIntegerLiteral(2)), LuaNilLiteral)
            return LuaBinaryOperation(LuaBinaryOperator.AND, result, writable)
        }

        // KL-041: a classifier owns one lazy KClass across the linked program. The
        // predicate shares the ordinary type test, even when two classifiers overlap.
        private fun MutableList<LuaStatement>.getClass(reference: IrGetClass): LuaExpression {
            val argument = reference.argument
            val type = argument.type.classOrNull
            // KL-041: a typed primitive keeps its classifier even when multiple types share a Lua number.
            if (type != null && (argument.type.isPrimitiveType() || symbols.isSupportedArray(type))) {
                statement(argument)
                return classReference(type, argument.type)
            }
            // The reference type already accounts for bound receivers and excludes the hidden continuation.
            if (type != symbols.builtIns.kFunctionClass && (argument.type.isKFunction() || argument.type.isKSuspendFunction())) {
                val arity = (argument.type as IrSimpleType).arguments.size - 1
                val classifier = symbols.builtIns.functionN(arity).symbol
                statement(argument)
                return classReference(classifier, classifier.defaultType)
            }
            if (type == symbols.builtIns.anyClass) return erasedClass(receiver(argument))
            if (type == null || type !in classes.symbols || type.owner.isExternal) {
                unsupported("runtime class reference outside the Kotlin class hierarchy")
            }
            return runtimeClass(type, expression(argument))
        }

        private fun MutableList<LuaStatement>.unmatchedSubject(call: IrCall): LuaCall {
            val argument = requireNotNull(call.arguments.single())
            // FIR narrows nullable subjects to Any on the synthetic else edge.
            val subject = if (argument is IrTypeOperatorCall && argument.operator == IrTypeOperator.IMPLICIT_CAST) {
                argument.argument
            } else argument
            val value = receiver(subject)
            val type = subject.type.classOrNull
            val classifier = when {
                type == null -> LuaNilLiteral
                type in classes.symbols && (type.owner.modality == Modality.SEALED || type.owner.isEnumClass) ->
                    runtimeClass(type, value)
                subject.type.isPrimitiveType() -> classReference(type, subject.type)
                else -> LuaNilLiteral
            }
            return runtimeCall(LuaRuntimeIntrinsic.THROW_NO_WHEN_BRANCH, listOf(value, classifier))
        }

        // KL-041: native numbers lose their declared width across Any. As in getKClassFromExpression
        // in Kotlin/JS, only integral numbers in the signed Int range acquire the Int classifier.
        private fun MutableList<LuaStatement>.erasedClass(value: LuaName): LuaName {
            val result = temporary(LuaNilLiteral)
            val tag = temporary(LuaCall(LuaBuiltIns.type, listOf(value)))
            fun tagged(name: String) = LuaBinaryOperation(LuaBinaryOperator.EQ, tag, LuaStringLiteral(name.encodeToByteArray()))
            fun assign(target: IrClassSymbol) = LuaBlock(buildList {
                val slot = classReference(target, target.defaultType)
                add(LuaAssignment(result, slot))
            })
            val range = LuaBinaryOperation(
                LuaBinaryOperator.AND,
                LuaBinaryOperation(LuaBinaryOperator.GE, value, integerConstant(Int.MIN_VALUE)),
                LuaBinaryOperation(LuaBinaryOperator.LE, value, integerConstant(Int.MAX_VALUE)),
            )
            val integral = LuaBinaryOperation(
                LuaBinaryOperator.EQ, LuaBinaryOperation(LuaBinaryOperator.MOD, value, LuaIntegerLiteral(1)), LuaIntegerLiteral(0)
            )
            val number = LuaIf(
                LuaBinaryOperation(LuaBinaryOperator.AND, range, integral),
                assign(symbols.builtIns.intClass), assign(symbols.builtIns.doubleClass)
            )
            val instance = mutableListOf<LuaStatement>()
            val actual = instance.runtimeClass(symbols.builtIns.anyClass, value)
            instance += LuaAssignment(result, actual)
            val other = LuaIf(tagged("boolean"), assign(symbols.builtIns.booleanClass), LuaBlock(instance))
            add(LuaIf(tagged("number"), LuaBlock(listOf(number)), LuaBlock(listOf(other))))
            return result
        }

        private fun MutableList<LuaStatement>.runtimeClass(type: IrClassSymbol, value: LuaExpression): LuaExpression {
            // getmetatable on a Kotlin instance returns the protected class descriptor.
            // Index the same lazy cache as T::class, using descriptors for factories and integers for values.
            fun register(candidate: IrClassSymbol, descriptor: LuaName, classifier: IrClassSymbol = candidate) {
                if (!classFactories.add(candidate)) return
                val body = mutableListOf<LuaStatement>()
                val slot = body.classReference(classifier, classifier.defaultType, factoryOwner = candidate)
                statements += LuaFunctionAssignment(LuaIndex(classCache, descriptor), emptyList(), LuaBlock(body, LuaReturn(slot)))
            }
            if (type == symbols.builtIns.anyClass) {
                register(type, classes.anyDescriptor)
                for ([array, kind] in symbols.arrayKinds) register(array, arrays.metatable(kind))
            }
            for (candidate in classes.symbols) {
                val klass = candidate.owner
                if (klass.modality == Modality.ABSTRACT || klass.modality == Modality.SEALED || !klass.isSubclassOf(type.owner)) continue
                register(candidate, classes.classValue(klass), boxedClassifiers[candidate] ?: candidate)
            }
            val descriptor = LuaCall(LuaBuiltIns.getmetatable, listOf(value))
            return LuaCall(temporary(LuaIndex(classCache, descriptor)), emptyList())
        }

        private fun classSlot(target: IrClassSymbol): LuaIndex = classReferences.getOrPut(target) {
            LuaIndex(classCache, LuaIntegerLiteral(classReferences.size + 1L))
        }

        // Like JS class metadata, keep references to object accessors. Only a matching lookup
        // enters the accessor, including for a companion with a static initialization guard.
        private fun MutableList<LuaStatement>.associatedObjects(klass: IrClass): LuaExpression {
            if (klass.annotations.isEmpty()) return LuaNilLiteral
            val key = freshName()
            val branches = klass.annotations.mapNotNull { annotation ->
                val marker = annotation.classSymbol
                if (!marker.owner.hasAnnotation(associatedObjectKey)) return@mapNotNull null
                val reference = annotation.argumentMapping.values.singleOrNull() as? IrClassReference ?: return@mapNotNull null
                val target = reference.symbol as? IrClassSymbol ?: return@mapNotNull null
                if (target.owner.kind != ClassKind.OBJECT) return@mapNotNull null
                val body = mutableListOf<LuaStatement>()
                val owner = target.owner.parent
                if (target.owner.isCompanion && owner is IrClass) {
                    val guard = if (owner.isEnumClass) classes.enumValues(owner) else fileInitializers.guard(owner)
                    if (guard != null) body += LuaCallStatement(guard)
                }
                LuaIf(LuaBinaryOperation(LuaBinaryOperator.EQ, key, classSlot(marker)),
                    LuaBlock(body, LuaReturn(classes.objectValue(target))))
            }
            if (branches.isEmpty()) return LuaNilLiteral
            val lookup = freshName()
            add(LuaLocalFunction(lookup, listOf(key), LuaBlock(branches, LuaReturn(LuaNilLiteral))))
            return lookup
        }

        private fun MutableList<LuaStatement>.classReference(
            target: IrClassSymbol, type: IrType, factoryOwner: IrClassSymbol? = null,
        ): LuaExpression {
            val klass = target.owner
            if (klass.isExternal && klass.kind == ClassKind.INTERFACE) unsupported("external interface class reference")
            val slot = classSlot(target)
            val value = freshName()
            val predicate = freshName()
            val body = mutableListOf<LuaStatement>()
            // Descriptor factories are top-level and cannot capture a function-local runtime helper.
            val check = if (klass.kind == ClassKind.ANNOTATION_CLASS && target !in classes.symbols) {
                // A binary-only annotation has a classifier but no runtime instances.
                LuaBooleanLiteral(false)
            } else if (factoryOwner != null && !type.isAny() && !symbols.isSupportedArray(target)) {
                classes.instanceCheck(runtime.isInstance, value, factoryOwner)
            } else {
                body.typeCheckNonNull(value, type.makeNotNull())
            }
            val name = if (klass.name.isSpecial) LuaNilLiteral else stringFromBytes(LuaStringLiteral(klass.name.asString().encodeToByteArray()))
            val initialize = mutableListOf<LuaStatement>()
            initialize += LuaLocalFunction(predicate, listOf(value), LuaBlock(body, LuaReturn(check)))
            val lookup = initialize.associatedObjects(klass)
            val create = runtimeCall(LuaRuntimeIntrinsic.CREATE_KCLASS, listOf(name, predicate, lookup))
            initialize += LuaIndexAssignment(slot, create)
            add(LuaIf(LuaBinaryOperation(LuaBinaryOperator.EQ, slot, LuaNilLiteral), LuaBlock(initialize)))
            return slot
        }

        private fun MutableList<LuaStatement>.typeCheckNonNull(value: LuaName, type: IrType, typedScalar: Boolean = false): LuaExpression {
            // As in JS TypeOperatorLowering, only the upper bounds survive erasure.
            val parameter = type.classifierOrNull as? IrTypeParameterSymbol
            if (parameter != null) {
                return parameter.owner.superTypes
                    .filterNot { it.isNullableAny() }
                    .map { typeCheckNonNull(value, it.makeNotNull()) }
                    .reduceOrNull { left, right -> LuaBinaryOperation(LuaBinaryOperator.AND, left, right) }
                    ?: LuaBooleanLiteral(true)
            }
            val target = type.classOrNull ?: unsupported("type operand")
            if (type.isNothing()) return LuaBooleanLiteral(false)
            if (type.isUnit()) return LuaCall(LuaBuiltIns.rawequal, listOf(value, unitValue()))
            fun nativeType(category: String) = LuaBinaryOperation(
                LuaBinaryOperator.EQ, LuaCall(LuaBuiltIns.type, listOf(value)), LuaStringLiteral(category.encodeToByteArray())
            )
            // The common inliner substitutes reified operands. Nested type arguments
            // remain erased, and KL-014 function predicates ignore arity.
            val native = LuaNativeType.fromClassId(target.owner.classId)
            return when {
                target.owner.isExternal && target.owner.kind == ClassKind.INTERFACE -> LuaBooleanLiteral(true)
                symbols.isSupportedArray(target) -> arrays.matches(value, symbols.arrayKinds.getValue(target))
                typedScalar -> LuaBinaryOperation(LuaBinaryOperator.NEQ, value, LuaNilLiteral)
                target == symbols.builtIns.charClass || target in symbols.unsignedKinds -> {
                    val factory = if (target == symbols.builtIns.charClass) LuaRuntimeIntrinsic.BOX_CHAR else symbols.unsignedKinds.getValue(target).box
                    val klass = runtimeFunctions[factory]?.owner?.returnType?.classOrNull
                        ?: unsupported("missing K${target.owner.name}. Supply the Lua runtime KLIB with -libraries")
                    classes.instanceCheck((localRuntime ?: runtime).isInstance, value, klass)
                }
                target == numberClass -> {
                    // Both integer and floating representations are Numbers, even under strong checks.
                    val nativeNumber = nativeType("number")
                    val number = if (target !in classes.symbols) nativeNumber else LuaBinaryOperation(
                        LuaBinaryOperator.OR, nativeNumber, classes.instanceCheck((localRuntime ?: runtime).isInstance, value, target),
                    )
                    val boxedLong = runtimeFunctions[LuaRuntimeIntrinsic.FROM_BITS]?.owner?.returnType?.classOrNull
                    if (luaLongAsNumber || boxedLong == null || boxedLong !in classes.symbols) number
                    else LuaBinaryOperation(
                        LuaBinaryOperator.OR, number,
                        classes.instanceCheck((localRuntime ?: runtime).isInstance, value, boxedLong),
                    )
                }
                type.isLong() && !luaLongAsNumber -> {
                    val klass = runtimeFunctions[LuaRuntimeIntrinsic.FROM_BITS]?.owner?.returnType?.classOrNull
                        ?: unsupported("missing KLong. Supply the Lua runtime KLIB with -libraries")
                    classes.instanceCheck((localRuntime ?: runtime).isInstance, value, klass)
                }
                type.isAny() -> LuaBinaryOperation(LuaBinaryOperator.NEQ, value, LuaNilLiteral)
                type.isBoolean() -> nativeType("boolean")
                type.isString() && stringClass != null -> classes.instanceCheck((localRuntime ?: runtime).isInstance, value, stringClass)
                type.isString() -> nativeType("string")
                target.owner.classId == StandardClassIds.Comparable -> LuaBinaryOperation(
                    LuaBinaryOperator.OR, runtimeCall(LuaRuntimeIntrinsic.ERASED_COMPARABLE, listOf(value)),
                    classes.instanceCheck((localRuntime ?: runtime).isInstance, value, target),
                )
                target.owner.classId == StandardClassIds.Collection || target.owner.classId == StandardClassIds.Iterable ->
                    symbols.unsignedArrayIterators.keys.fold<LuaArrayKind, LuaExpression>(
                        classes.instanceCheck((localRuntime ?: runtime).isInstance, value, target)
                    ) { check, kind -> LuaBinaryOperation(LuaBinaryOperator.OR, check, arrays.matches(value, kind)) }
                target.owner.classId == StandardClassIds.CharSequence && stringClass == null -> LuaBinaryOperation(
                    LuaBinaryOperator.OR, nativeType("string"),
                    classes.instanceCheck((localRuntime ?: runtime).isInstance, value, target),
                )
                type.isLong() || type.classOrNull in symbols.numberClasses -> {
                    if (!luaStrongNumberCheck) nativeType("number")
                    else {
                        val category = if (target in symbols.floatingClasses) "float" else "integer"
                        val subtype = LuaCall(LuaBuiltIns.type, listOf(value), qualifier = LuaName("math"))
                        LuaBinaryOperation(LuaBinaryOperator.EQ, subtype, LuaStringLiteral(category.encodeToByteArray()))
                    }
                }
                target == symbols.builtIns.kCallableClass || type.isKFunction() || type.isKSuspendFunction() || symbols.isPropertyClass(target) ->
                    callableCheck(value, type)
                native != null -> nativeType(native.tag)
                type.isFunctionMarker() || type.isFunction() || type.isSuspendFunction() -> LuaCall(runtime.isFunction, listOf(value))
                else -> classes.instanceCheck((localRuntime ?: runtime).isInstance, value, target)
            }
        }

        private fun MutableList<LuaStatement>.typeOperator(call: IrTypeOperatorCall): LuaExpression {
            if (call.operator == IrTypeOperator.IMPLICIT_DYNAMIC_CAST) return fromDynamic(call)
            if (call.operator == IrTypeOperator.IMPLICIT_CAST) return expression(call.argument)
            val target = call.typeOperand.classOrNull
            // A suspend reference also implements its corresponding SuspendFunctionN.
            // Casting to that erased supertype only changes the type arguments.
            if (call.operator == IrTypeOperator.CAST && call.typeOperand.isSuspendFunctionOrKFunction() &&
                target != null && call.argument.type.isSubtypeOfClass(target) && !call.argument.type.isNullable()
            ) return expression(call.argument)
            // Char and unsigned scalars keep their unboxed representation across nullability changes. A safe cast
            // already has the right result for nil. Only a hard narrowing cast can fail.
            val typedScalar = (target == symbols.builtIns.charClass || target in symbols.unsignedKinds) &&
                    call.argument.type.classOrNull == target
            if (typedScalar && (call.operator == IrTypeOperator.SAFE_CAST || call.operator == IrTypeOperator.CAST)) {
                if (call.operator == IrTypeOperator.CAST && !call.typeOperand.isNullable() && call.argument.type.isNullable()) {
                    return checkedNotNull(call.argument)
                }
                return expression(call.argument)
            }
            // Like K/JS TypeOperatorLowering, evaluate once and reuse the operand on success.
            val value = receiver(call.argument)
            // A typed unsigned value or Char can share a native number with Int, but
            // checked casts must give the same answer as after boxing through Any.
            val source = call.argument.type.classOrNull
            val distinctScalar = (source in symbols.unsignedKinds || source == symbols.builtIns.charClass) &&
                    (target in symbols.numberClasses || target == symbols.builtIns.longClass)
            val check = if (distinctScalar) LuaBooleanLiteral(false) else typeCheckNonNull(value, call.typeOperand.makeNotNull(), typedScalar)
            val matches = if (call.typeOperand.isNullable()) {
                LuaBinaryOperation(LuaBinaryOperator.OR, LuaBinaryOperation(LuaBinaryOperator.EQ, value, LuaNilLiteral), check)
            } else check
            return when (call.operator) {
                IrTypeOperator.INSTANCEOF -> matches
                IrTypeOperator.NOT_INSTANCEOF -> LuaUnaryOperation(LuaUnaryOperator.NOT, matches)
                IrTypeOperator.CAST -> {
                    if (!call.typeOperand.isNullable()) {
                        failIf(LuaBinaryOperation(LuaBinaryOperator.EQ, value, LuaNilLiteral), LuaExceptionClass.NULL_POINTER)
                    }
                    failIf(LuaUnaryOperation(LuaUnaryOperator.NOT, matches), LuaExceptionClass.CLASS_CAST)
                    value
                }
                IrTypeOperator.SAFE_CAST -> {
                    val result = temporary(LuaNilLiteral)
                    add(LuaIf(matches, LuaBlock(listOf(LuaAssignment(result, value)))))
                    result
                }
                else -> unsupported("type operator ${call.operator}")
            }
        }

        private fun IrCall.isExternalBinding(): Boolean {
            val function = symbol.owner
            if ((function.parent as? IrClass)?.isNativeBinding() == true) return !isNativeIndexer()
            return function.parent is IrPackageFragment &&
                    (function.isExternal || function.correspondingPropertySymbol?.owner?.isExternal == true)
        }

        private fun MutableList<LuaStatement>.externalSlot(call: IrCall): LuaExpression {
            val function = call.symbol.owner
            val property = function.correspondingPropertySymbol?.owner ?: function
            return externalSlot(property, call.dispatchReceiver?.let { receiver(it) })
        }

        private fun MutableList<LuaStatement>.externalSlot(declaration: IrDeclarationWithName, self: LuaName?): LuaExpression =
            if (self != null) declaration.nativeSlot(self)
            else imports.resolve(declaration, { runtime.globals }) { temporary(it) }

        private fun MutableList<LuaStatement>.externalCall(call: IrCall): LuaExpression {
            // Lookup precedes argument evaluation. Preserve the same receiver for self.
            val self = call.dispatchReceiver?.let { receiver(it) }
            val function = call.symbol.owner
            val direct = function.isOperator && function.name == OperatorNameConventions.INVOKE
            if (function.isOperator && !direct) {
                if (self == null || function.parameters.any { it.kind == IrParameterKind.Context || it.kind == IrParameterKind.ExtensionReceiver }) {
                    unsupported("external operator receiver")
                }
                return externalOperator(call, self)
            }
            val callee = if (direct) self ?: unsupported("external invoke receiver") else temporary(externalSlot(function, self))
            val passSelf = self != null && !direct && !function.hasAnnotation(luaStatic)
            val args = call.arguments.drop(if (self == null) 0 else 1)
            val vararg = function.parameters.indexOfFirst { it.varargElementType != null }
            if (vararg >= 0 && vararg != function.parameters.lastIndex) unsupported("non-final external vararg")
            val fixed = if (vararg < 0) args else args.dropLast(1)
            val tail = if (vararg < 0) null else args.last()
            val prefix = mutableListOf<LuaExpression>()
            if (passSelf) prefix += requireNotNull(self)
            // FIR has already ordered named argument effects. Explicit null is an IR
            // expression. Only missing slots after the last supplied value disappear.
            val supplied = fixed.indexOfLast { it != null } + 1
            for (argument in fixed.take(supplied)) {
                prefix += if (argument == null) LuaNilLiteral else temporary(ordinaryArgument(argument))
            }
            if (tail == null || tail is IrVararg && tail.elements.isEmpty()) return LuaCall(callee, prefix)
            if (tail is IrVararg && supplied == fixed.size) {
                val invocation = nativeCall(callee, tail.elements)
                return invocation.copy(arguments = prefix + invocation.arguments)
            }
            // A spread producing zero arguments must not force trailing omissions
            // to become nil. Count the results before deciding whether to keep gaps.
            val buffer = LuaArgumentBuffer(arrays, ::freshName)
            buffer.declare(this)
            val gaps = LuaIntegerLiteral((fixed.size - supplied).toLong())
            add(LuaAssignment(buffer.size, gaps))
            if (tail is IrVararg) {
                for (element in tail.elements) {
                    when (element) {
                        is IrSpreadElement -> appendSpread(buffer, element.expression)
                        is IrExpression -> addAll(buffer.append(ordinaryArgument(element)))
                        else -> unsupported("external vararg element")
                    }
                }
            } else appendSpread(buffer, tail)
            add(LuaIf(LuaBinaryOperation(LuaBinaryOperator.EQ, buffer.size, gaps),
                LuaBlock(listOf(LuaAssignment(buffer.size, LuaIntegerLiteral(0))))))
            return LuaCall(callee, prefix + runtime.unpack(buffer.values, buffer.size))
        }

        // KL-045. Both operator syntax and explicit calls use the resolved external declaration.
        private fun MutableList<LuaStatement>.externalOperator(call: IrCall, self: LuaName): LuaExpression {
            val operator = when (val name = call.symbol.owner.name) {
                OperatorNameConventions.UNARY_MINUS -> return LuaUnaryOperation(LuaUnaryOperator.NEGATE, self)
                OperatorNameConventions.PLUS -> LuaBinaryOperator.ADD
                OperatorNameConventions.MINUS -> LuaBinaryOperator.SUB
                OperatorNameConventions.TIMES -> LuaBinaryOperator.MUL
                OperatorNameConventions.DIV -> LuaBinaryOperator.DIV
                OperatorNameConventions.REM -> LuaBinaryOperator.MOD
                else -> unsupported("external operator $name")
            }
            val right = call.arguments[1] ?: unsupported("missing external operand")
            return LuaBinaryOperation(operator, self, ordinaryArgument(right))
        }

        private fun IrCall.isNativeIndexer(): Boolean {
            val function = symbol.owner
            return function.isOperator && (function.name == OperatorNameConventions.GET || function.name == OperatorNameConventions.SET) &&
                    (function.parent as? IrClass)?.let { it.classId == luaTable || it.isNativeBinding() } == true
        }

        private fun MutableList<LuaStatement>.nativeIndex(call: IrCall): LuaIndex {
            if (call.symbol.owner.parameters.size != (if (call.symbol.owner.name == OperatorNameConventions.GET) 2 else 3)) {
                unsupported("external indexer with multiple keys")
            }
            val table = receiver(call.dispatchReceiver)
            val key = requireNotNull(call.arguments[1])
            return LuaIndex(table, if (key is IrConst) expression(key) else temporary(ordinaryArgument(key)))
        }

        private fun IrCall.isFunctionInvoke(): Boolean =
            symbol in symbols.propertyReads ||
                    symbol.owner.name == OperatorNameConventions.INVOKE &&
                    (symbol.owner.dispatchReceiverParameter?.type?.let { it.isFunctionOrKFunction() || it.isSuspendFunctionOrKFunction() } == true || isLuaFunctionInvoke())

        private fun IrCall.isLuaFunctionInvoke(): Boolean = (symbol.owner.parent as? IrClass)?.classId == luaFunction

        private fun MutableList<LuaStatement>.invokeFunction(call: IrCall): LuaCall {
            val callee = receiver(call.dispatchReceiver)
            if (call.isLuaFunctionInvoke()) {
                val args = when (val argument = call.arguments.last()) {
                    null -> emptyList()
                    is IrVararg -> argument.elements
                    else -> unsupported("LuaFunction vararg")
                }
                return nativeCall(callee, args)
            }
            return LuaCall(callee, arguments(call.arguments.drop(1)))
        }

        private fun MutableList<LuaStatement>.divisionCheck(isZero: LuaExpression) {
            failIf(isZero, LuaExceptionClass.ARITHMETIC, LuaStringLiteral("/ by zero".encodeToByteArray()))
        }

        // Keep signed storage like Kotlin/JS. A binary64 number represents every
        // UInt exactly, so widen before unsigned comparison, division or conversion.
        private fun magnitude(value: LuaExpression, kind: LuaUnsignedKind): LuaExpression =
            LuaBinaryOperation(LuaBinaryOperator.MOD, value, LuaIntegerLiteral(1L shl kind.width))

        private fun unsignedLong(value: LuaExpression, kind: LuaUnsignedKind): LuaExpression {
            val low = if (kind == LuaUnsignedKind.UInt) value else magnitude(value, kind)
            return runtimeCall(LuaRuntimeIntrinsic.FROM_BITS, listOf(low, LuaIntegerLiteral(0)))
        }

        private fun IrCall.isStringPlus(): Boolean =
            symbol == symbols.memberStringPlus || symbol == symbols.extensionStringPlus || symbol == runtimeStringPlus

        private fun MutableList<LuaStatement>.concatenate(arguments: List<IrExpression>): LuaExpression {
            // Each nested Kotlin string concatenation keeps its callee and arguments live.
            // Accumulate longer templates in one register, rendering interpolations in source order.
            if (stringClass != null && arguments.size > 2) {
                fun render(argument: IrExpression) = renderText(ordinaryArgument(argument), argument.type)
                val result = temporary(render(arguments.first()))
                for (index in 1 until arguments.size) {
                    val next = render(arguments[index])
                    add(LuaAssignment(result, runtimeCall(LuaRuntimeIntrinsic.STRING_CONCAT, listOf(result, next))))
                }
                return result
            }
            val parts = arguments.map { argument ->
                // An override may mutate state read by the next interpolation.
                val part = renderText(ordinaryArgument(argument), argument.type)
                if (arguments.size == 1 || part is LuaStringLiteral) part else temporary(part)
            }
            return parts.reduceRight { left, right ->
                if (stringClass != null) runtimeCall(LuaRuntimeIntrinsic.STRING_CONCAT, listOf(left, right))
                else LuaBinaryOperation(LuaBinaryOperator.CONCAT, left, right)
            }
        }

        private fun kotlinText(value: LuaExpression): LuaCall {
            val decode = runtimeFunctions[LuaRuntimeIntrinsic.STRING_FROM_UTF8]
                ?: return LuaCall(runtime.nullableToString, listOf(value))
            emit(decode.owner)
            return LuaCall(runtime.nullableToString, listOf(value, classes.objectMethod, names.getValue(decode)))
        }

        private fun MutableList<LuaStatement>.renderText(value: LuaExpression, type: IrType, forPrint: Boolean = false): LuaExpression {
            val kind = symbols.unsignedKinds[type.classOrNull]
            val text = when {
                type.classOrNull == symbols.builtIns.charClass -> runtimeCall(LuaRuntimeIntrinsic.CHAR_TO_STRING, listOf(value))
                kind != null -> unsignedString(value, kind, type.isNullable())
                type.classOrNull == symbols.builtIns.longClass -> runtimeCall(LuaRuntimeIntrinsic.TO_STRING, listOf(value))
                type.isString() -> value
                type.isPrimitiveType() -> {
                    val render = if (type.classOrNull in symbols.floatingClasses) runtime.floatingToString else LuaName("tostring")
                    val bytes = LuaCall(render, listOf(value))
                    return if (forPrint) bytes else stringLiteral(bytes, false)
                }
                forPrint -> return LuaCall(runtime.nullableToString, listOf(value))
                else -> return kotlinText(value)
            }
            return if (forPrint) nativeString(text) else text
        }

        private fun MutableList<LuaStatement>.unsignedString(
            value: LuaExpression, kind: LuaUnsignedKind, nullable: Boolean = false,
        ): LuaExpression {
            if (kind == LuaUnsignedKind.ULong) return runtimeCall(LuaRuntimeIntrinsic.UNSIGNED_STRING, listOf(value))
            val bits = if (nullable) temporary(value) else value
            val text = LuaCall(LuaName("tostring"), listOf(magnitude(bits, kind)))
            if (!nullable) return stringLiteral(text, false)
            // Zero is truthy in both dialects, so only nil takes the fallback.
            val present = LuaBinaryOperation(LuaBinaryOperator.AND, bits, text)
            return stringLiteral(LuaBinaryOperation(LuaBinaryOperator.OR, present, LuaStringLiteral("null".encodeToByteArray())), false)
        }

        private fun MutableList<LuaStatement>.unsignedConversion(call: IrCall): LuaExpression {
            val target = symbols.unsignedKinds.getValue(requireNotNull(call.type.classOrNull))
            val argument = requireNotNull(call.arguments.single())
            val source = symbols.unsignedKinds[argument.type.classOrNull]
            val value = expression(argument)
            if (target == source) return value
            if (argument.type.classOrNull in symbols.floatingClasses) {
                val conversion = if (target == LuaUnsignedKind.ULong) LuaRuntimeIntrinsic.UNSIGNED_FROM_NUMBER else LuaRuntimeIntrinsic.UINT_FROM_NUMBER
                return runtimeCall(conversion, listOf(value))
            }
            if (target == LuaUnsignedKind.ULong) return when {
                source != null -> unsignedLong(value, source)
                argument.type.isLong() -> value
                else -> runtimeCall(LuaRuntimeIntrinsic.FROM_INT, listOf(value))
            }
            val low = when {
                source == LuaUnsignedKind.ULong || argument.type.isLong() -> runtimeCall(LuaRuntimeIntrinsic.TO_INT, listOf(value))
                source != null && source.width < target.width -> magnitude(value, source)
                else -> value
            }
            return intrinsics.normalizeInt(low, target.width)
        }

        private fun MutableList<LuaStatement>.unsignedOperation(call: IrCall, op: Name, kind: LuaUnsignedKind): LuaExpression {
            val args = arguments(call.arguments)
            val bits = args.first()
            val width = symbols.unsignedKinds[call.type.classOrNull]?.width ?: kind.width
            val value = magnitude(bits, kind)
            when (op) {
                OperatorNameConventions.TO_STRING -> return unsignedString(bits, kind)
                OperatorNameConventions.HASH_CODE -> return bits
                OperatorNameConventions.TO_LONG -> return unsignedLong(bits, kind)
                OperatorNameConventions.TO_FLOAT, OperatorNameConventions.TO_DOUBLE -> return intrinsics.toFloatingPoint(value)
                OperatorNameConventions.TO_BYTE, OperatorNameConventions.TO_SHORT, OperatorNameConventions.TO_INT ->
                    return intrinsics.normalizeInt(value, symbols.integerWidths.getValue(requireNotNull(call.type.classOrNull)))
                OperatorNameConventions.INC -> return intrinsics.normalizeInt(LuaBinaryOperation(LuaBinaryOperator.ADD, bits, LuaIntegerLiteral(1)), width)
                OperatorNameConventions.DEC -> return intrinsics.normalizeInt(LuaBinaryOperation(LuaBinaryOperator.SUB, bits, LuaIntegerLiteral(1)), width)
                OperatorNameConventions.INV -> return LuaBinaryOperation(LuaBinaryOperator.SUB, integerConstant(-1), bits)
                OperatorNameConventions.SHL -> return intrinsics.shift(symbols.intShl, bits, args.last())
                OperatorNameConventions.SHR -> return intrinsics.shift(symbols.intUshr, bits, args.last())
            }
            val other = symbols.unsignedKinds[call.arguments.last()?.type?.classOrNull] ?: unsupported("unsigned operation $op")
            val right = magnitude(args.last(), other)
            val result = when (op) {
                OperatorNameConventions.COMPARE_TO -> return intrinsics.compareIntegers(temporary(value), temporary(right))
                OperatorNameConventions.PLUS -> LuaBinaryOperation(LuaBinaryOperator.ADD, value, right)
                OperatorNameConventions.MINUS -> LuaBinaryOperation(LuaBinaryOperator.SUB, value, right)
                OperatorNameConventions.TIMES -> return intrinsics.multiplyInt(temporary(value), temporary(right))
                OperatorNameConventions.DIV, OperatorNameConventions.REM -> {
                    val dividend = temporary(value)
                    val divisor = temporary(right)
                    if (integerDivisionCheck) divisionCheck(LuaBinaryOperation(LuaBinaryOperator.EQ, divisor, LuaIntegerLiteral(0)))
                    intrinsics.divideInt(dividend, divisor, remainder = op == OperatorNameConventions.REM)
                }
                OperatorNameConventions.AND, OperatorNameConventions.OR, OperatorNameConventions.XOR -> {
                    val symbol = when (op) {
                        OperatorNameConventions.AND -> symbols.builtIns.intAndSymbol
                        OperatorNameConventions.OR -> symbols.intOr
                        else -> symbols.builtIns.intXorSymbol
                    }
                    intrinsics.bitwise(symbol, temporary(bits), temporary(args.last()), localRuntime ?: runtime)
                }
                else -> unsupported("unsigned operation $op")
            }
            return intrinsics.normalizeInt(result, width)
        }

        private fun numberConversion(value: LuaName, target: IrClassSymbol): LuaExpression {
            val toLong = target == symbols.builtIns.longClass
            val floating = target in symbols.floatingClasses
            val scalar = when {
                toLong -> runtimeCall(LuaRuntimeIntrinsic.FROM_NUMBER, listOf(value))
                floating -> intrinsics.toFloatingPoint(value)
                else -> LuaCall((localRuntime ?: runtime).numberToInt, listOf(value))
            }
            // A Number holds either a native number or a KLong. In long-as-number mode
            // distinguish native integers before truncating a float or narrowing a Long.
            val integral = if (luaLongAsNumber) {
                if (floating) return scalar
                if (toLong) value else intrinsics.normalizeInt(value)
            } else if (toLong) {
                if (nativeLong) unboxLong(value) else value
            } else {
                // The erased receiver already has the carrier expected by the runtime.
                val intrinsic = if (floating) LuaRuntimeIntrinsic.TO_NUMBER else LuaRuntimeIntrinsic.TO_INT
                LuaCall(runtimeFunction(intrinsic), listOf(value))
            }
            val kind = if (luaLongAsNumber) "integer" else "table"
            val type = if (luaLongAsNumber) LuaCall(LuaBuiltIns.type, listOf(value), qualifier = LuaName("math"))
                       else LuaCall(LuaBuiltIns.type, listOf(value))
            val isLong = LuaBinaryOperation(LuaBinaryOperator.EQ, type, LuaStringLiteral(kind.encodeToByteArray()))
            // Both results are numeric or boxed, so even zero is truthy in Lua.
            val converted = LuaBinaryOperation(LuaBinaryOperator.OR, LuaBinaryOperation(LuaBinaryOperator.AND, isLong, integral), scalar)
            val width = symbols.integerWidths[target]
            return if (width != null && width < Int.SIZE_BITS) intrinsics.normalizeInt(converted, width) else converted
        }

        private fun MutableList<LuaStatement>.longOperation(call: IrCall, operator: Name, unsigned: Boolean = false): LuaExpression {
            if (operator == OperatorNameConventions.UNARY_MINUS) {
                val literal = (call.arguments.single() as? IrConst)?.value as? Long
                if (literal != null) return longConstant(-literal)
            }
            if (operator == OperatorNameConventions.TO_DOUBLE || operator == OperatorNameConventions.TO_FLOAT) {
                val conversion = if (unsigned) LuaRuntimeIntrinsic.UNSIGNED_TO_NUMBER else LuaRuntimeIntrinsic.TO_NUMBER
                return intrinsics.toFloatingPoint(runtimeCall(conversion, arguments(call.arguments)))
            }
            // The resolved overload determines the operand widths even for T : Long.
            val parameters = call.symbol.owner.parameters
            if (parameters.any { it.type.classOrNull in symbols.floatingClasses }) {
                val values = arguments(call.arguments)
                if (operator == OperatorNameConventions.TO_LONG) return runtimeCall(LuaRuntimeIntrinsic.FROM_NUMBER, values)
                val numbers = values.mapIndexed { index, value ->
                    if (parameters[index].type.isLong()) runtimeCall(LuaRuntimeIntrinsic.TO_NUMBER, listOf(value)) else value
                }
                if (operator == OperatorNameConventions.COMPARE_TO) return LuaCall((localRuntime ?: runtime).compareNumbers, numbers)
                return intrinsics.floatingOperation(operator, numbers) ?: unsupported("mixed Long operation $operator")
            }
            // Shift counts remain Int, including negative and oversized counts.
            when (operator) {
                OperatorNameConventions.SHL -> return runtimeCall(LuaRuntimeIntrinsic.SHL, arguments(call.arguments))
                OperatorNameConventions.SHR -> return runtimeCall(if (unsigned) LuaRuntimeIntrinsic.USHR else LuaRuntimeIntrinsic.SHR, arguments(call.arguments))
                OperatorNameConventions.USHR -> return runtimeCall(LuaRuntimeIntrinsic.USHR, arguments(call.arguments))
            }
            val operands = arguments(call.arguments).mapIndexed { index, value ->
                val type = parameters[index].type
                when {
                    type.isLong() || type.isULong() -> value
                    unsigned -> unsignedLong(value, symbols.unsignedKinds.getValue(requireNotNull(type.classOrNull)))
                    else -> runtimeCall(LuaRuntimeIntrinsic.FROM_INT, listOf(value))
                }
            }
            if (nativeLong) {
                when (operator) {
                    OperatorNameConventions.PLUS -> return LuaBinaryOperation(LuaBinaryOperator.ADD, operands.first(), operands.last())
                    OperatorNameConventions.MINUS -> return LuaBinaryOperation(LuaBinaryOperator.SUB, operands.first(), operands.last())
                    OperatorNameConventions.TIMES -> return LuaBinaryOperation(LuaBinaryOperator.MUL, operands.first(), operands.last())
                    OperatorNameConventions.UNARY_MINUS -> return LuaUnaryOperation(LuaUnaryOperator.NEGATE, operands.single())
                    OperatorNameConventions.INC -> return LuaBinaryOperation(LuaBinaryOperator.ADD, operands.single(), LuaIntegerLiteral(1))
                    OperatorNameConventions.DEC -> return LuaBinaryOperation(LuaBinaryOperator.SUB, operands.single(), LuaIntegerLiteral(1))
                }
            }
            return when (operator) {
                OperatorNameConventions.COMPARE_TO -> runtimeCall(if (unsigned) LuaRuntimeIntrinsic.UNSIGNED_COMPARE else LuaRuntimeIntrinsic.COMPARE, operands)
                OperatorNameConventions.TO_LONG, OperatorNameConventions.UNARY_PLUS -> operands.single()
                OperatorNameConventions.HASH_CODE -> runtimeCall(LuaRuntimeIntrinsic.HASH_CODE, operands)
                OperatorNameConventions.TO_STRING -> runtimeCall(if (unsigned) LuaRuntimeIntrinsic.UNSIGNED_STRING else LuaRuntimeIntrinsic.TO_STRING, operands)
                OperatorNameConventions.TO_INT -> runtimeCall(LuaRuntimeIntrinsic.TO_INT, operands)
                OperatorNameConventions.TO_BYTE, OperatorNameConventions.TO_SHORT -> {
                    val width = symbols.integerWidths.getValue(requireNotNull(call.type.classOrNull))
                    intrinsics.normalizeInt(runtimeCall(LuaRuntimeIntrinsic.TO_INT, operands), width)
                }
                OperatorNameConventions.UNARY_MINUS -> runtimeCall(LuaRuntimeIntrinsic.NEGATE, operands)
                OperatorNameConventions.TIMES -> runtimeCall(LuaRuntimeIntrinsic.MULTIPLY, operands)
                OperatorNameConventions.DIV, OperatorNameConventions.REM -> {
                    val divisor = (call.arguments[1] as? IrConst)?.value as? Number
                    val checked = integerDivisionCheck && (divisor == null || divisor.toLong() == 0L)
                    val left = if (checked) temporary(operands[0]) else operands[0]
                    val right = if (checked) temporary(operands[1]) else operands[1]
                    if (checked) divisionCheck(runtimeCall(LuaRuntimeIntrinsic.IS_ZERO, listOf(right)))
                    val remainder = LuaBooleanLiteral(operator == OperatorNameConventions.REM)
                    val result = runtimeCall(if (unsigned) LuaRuntimeIntrinsic.UNSIGNED_DIV_MOD else LuaRuntimeIntrinsic.DIV_MOD, listOf(left, right, remainder))
                    // ULong.mod returns the divisor's type, which may use a narrower carrier.
                    val width = symbols.unsignedKinds[call.type.classOrNull]?.width
                    if (width != null && width < 64) {
                        intrinsics.normalizeInt(runtimeCall(LuaRuntimeIntrinsic.TO_INT, listOf(result)), width)
                    } else result
                }
                OperatorNameConventions.PLUS -> runtimeCall(LuaRuntimeIntrinsic.ADD, operands)
                OperatorNameConventions.MINUS -> runtimeCall(LuaRuntimeIntrinsic.SUBTRACT, operands)
                OperatorNameConventions.INC -> runtimeCall(LuaRuntimeIntrinsic.ADD, operands + longConstant(1))
                OperatorNameConventions.DEC -> runtimeCall(LuaRuntimeIntrinsic.SUBTRACT, operands + longConstant(1))
                OperatorNameConventions.AND -> runtimeCall(LuaRuntimeIntrinsic.AND, operands)
                OperatorNameConventions.OR -> runtimeCall(LuaRuntimeIntrinsic.OR, operands)
                OperatorNameConventions.XOR -> runtimeCall(LuaRuntimeIntrinsic.XOR, operands)
                OperatorNameConventions.INV -> runtimeCall(LuaRuntimeIntrinsic.INV, operands)
                else -> unsupported("Long operation $operator")
            }
        }

        private fun MutableList<LuaStatement>.objectEquals(values: List<LuaExpression>, erased: Boolean): LuaCall {
            val fallback = if (erased) runtimeCall(LuaRuntimeIntrinsic.ERASED_EQUALS, values) else LuaCall(LuaBuiltIns.rawequal, values)
            if (!classes.hasOverrides(classes.equalsMethod)) return fallback
            val self = temporary(values.first())
            val method = temporary(classes.lookup(self, classes.equalsMethod, fallback.callee))
            return LuaCall(method, listOf(self, values.last()))
        }

        private fun MutableList<LuaStatement>.copyEnumValues(klass: IrClass, entries: LuaName): LuaName {
            val size = LuaIntegerLiteral(klass.declarations.count { it is IrEnumEntry }.toLong())
            val copy = temporary(LuaEmptyTable)
            addAll(arrays.initialize(copy, size))
            val slot = freshName()
            val store = LuaIndexAssignment(arrays.slot(copy, slot), LuaIndex(entries, slot))
            add(LuaNumericFor(slot, LuaIntegerLiteral(1), size, null, LuaBlock(listOf(store))))
            return copy
        }

        private fun MutableList<LuaStatement>.enumEntries(klass: IrClass): LuaExpression {
            val entries = temporary(classes.enumValues(klass))
            // The private holder indexes constants by name and by one-based ordinal.
            // Slot zero caches the read-only list independently of mutable values() copies.
            val cached = LuaIndex(entries, LuaIntegerLiteral(0))
            val initialize = buildList<LuaStatement> {
                val values = copyEnumValues(klass, entries)
                add(LuaIndexAssignment(cached, runtimeCall(LuaRuntimeIntrinsic.ENUM_ENTRIES, listOf(values))))
            }
            add(LuaIf(LuaBinaryOperation(LuaBinaryOperator.EQ, cached, LuaNilLiteral), LuaBlock(initialize)))
            return cached
        }

        private fun MutableList<LuaStatement>.enumOperation(call: IrCall): LuaExpression {
            val function = call.symbol.owner
            val klass = function.parent as IrClass
            return when ((function.body as? IrSyntheticBody)?.kind) {
                IrSyntheticBodyKind.ENUM_VALUES -> copyEnumValues(klass, temporary(classes.enumValues(klass)))
                IrSyntheticBodyKind.ENUM_ENTRIES -> enumEntries(klass)
                IrSyntheticBodyKind.ENUM_VALUEOF -> {
                    val name = temporary(nativeString(expression(requireNotNull(call.arguments.single()))))
                    val entries = temporary(classes.enumValues(klass))
                    val entry = temporary(LuaIndex(entries, name))
                    val prefix = LuaStringLiteral("No enum constant ${klass.kotlinFqName}.".encodeToByteArray())
                    failIf(LuaBinaryOperation(LuaBinaryOperator.EQ, entry, LuaNilLiteral), LuaExceptionClass.ILLEGAL_ARGUMENT,
                        LuaBinaryOperation(LuaBinaryOperator.CONCAT, prefix, name))
                    entry
                }
                else -> unsupported("enum operation ${function.name}")
            }
        }

        private fun MutableList<LuaStatement>.call(call: IrCall): LuaExpression {
            if (call.symbol == runtimeFunctions[LuaRuntimeIntrinsic.GET_CONTINUATION]) {
                if (completion == null) unsupported("continuation outside a suspend function")
                return frame
            }
            if (call.symbol.owner.isSuspend) return suspendCall(call)
            if (call.symbol == runtimeFunctions[LuaRuntimeIntrinsic.RAW_CONCAT]) {
                val [left, right] = arguments(call.arguments)
                return LuaBinaryOperation(LuaBinaryOperator.CONCAT, left, right)
            }
            if (call.symbol == runtimeFunctions[LuaRuntimeIntrinsic.RAW_POW]) {
                val [base, exponent] = arguments(call.arguments)
                return LuaBinaryOperation(LuaBinaryOperator.POW, base, exponent)
            }
            if (call.isStringPlus()) {
                // Follow only the left spine. A parenthesized right operand must finish
                // evaluating before the enclosing plus converts it to text.
                val reversed = mutableListOf<IrExpression>()
                var left: IrExpression = call
                while (left is IrCall && left.isStringPlus()) {
                    // String.plus takes Any?, but renderText consumes the typed scalar directly.
                    val right = requireNotNull(left.arguments[1])
                    reversed += if (right is IrComposite && right.origin == LuaStatementOrigin.BOX_SCALAR) {
                        right.statements.single() as IrExpression
                    } else right
                    left = requireNotNull(left.arguments[0])
                }
                reversed += left
                return concatenate(reversed.asReversed())
            }
            if (symbols.isCallableName(call.symbol)) {
                val callable = receiver(call.dispatchReceiver)
                return stringFromBytes(LuaIndex(callable, LuaIntegerLiteral(1)))
            }
            if (call.symbol == symbols.throwNoWhenBranchMatchedException) {
                return unmatchedSubject(call)
            }
            if (call.symbol == symbols.builtIns.noWhenBranchMatchedExceptionSymbol) {
                return exceptions.raise(classes.exception(LuaExceptionClass.NO_WHEN_BRANCH_MATCHED))
            }
            if (call.symbol == runtimeFunctions[LuaRuntimeIntrinsic.ENUM_ENTRIES_INTRINSIC]) {
                val klass = call.typeArguments.singleOrNull()?.classOrNull?.owner
                if (klass == null || !klass.isEnumClass) unsupported("enumEntries requires a concrete enum type")
                return enumEntries(klass)
            }
            if (call.symbol.owner.origin == IrDeclarationOrigin.ENUM_CLASS_SPECIAL_MEMBER) return enumOperation(call)
            if (call.isExternalBinding()) {
                if (call.symbol.owner.correspondingPropertySymbol != null) return externalSlot(call)
                val result = externalCall(call)
                return if (result is LuaCall && call.type !is IrDynamicType) LuaSingleResult(result) else result
            }
            if (call.isNativeIndexer()) return nativeIndex(call)
            if (call.isFunctionInvoke()) return invokeFunction(call)
            arrayMembership(call)?.let { return it.inBounds(arrays) }
            if (call.symbol.owner.name == OperatorNameConventions.CONTAINS && call.arguments.size == 2 &&
                call.arguments[1]?.type?.isInt() == true
            ) {
                val range = call.dispatchReceiver as? IrCall
                val operation = range?.progressionOperation(long = false)
                if (range != null && (operation == ProgressionOperation.CLOSED || operation == ProgressionOperation.OPEN_END)) {
                    val comparison = if (operation == ProgressionOperation.OPEN_END) LuaBinaryOperator.LT else LuaBinaryOperator.LE
                    val first = receiver(range.arguments[0])
                    val last = receiver(range.arguments[1])
                    val index = receiver(call.arguments[1])
                    return LuaBinaryOperation(
                        LuaBinaryOperator.AND,
                        LuaBinaryOperation(LuaBinaryOperator.GE, index, first),
                        LuaBinaryOperation(comparison, index, last),
                    )
                }
                if (range != null && range.isTextIndices()) {
                    val length = textLength(range)
                    val index = receiver(call.arguments[1])
                    return LuaBinaryOperation(
                        LuaBinaryOperator.AND,
                        LuaBinaryOperation(LuaBinaryOperator.GE, index, LuaIntegerLiteral(0)),
                        LuaBinaryOperation(LuaBinaryOperator.LT, index, length),
                    )
                }
            }
            primitiveRange(call)?.let { return it }
            if (call.type.classOrNull?.owner?.classId in symbols.longProgressions) {
                when (val operation = call.progressionOperation(long = true)) {
                    null -> Unit // A user function can return a range or progression.
                    ProgressionOperation.REVERSED -> return runtimeCall(LuaRuntimeIntrinsic.REVERSED, arguments(call.arguments))
                    ProgressionOperation.STEP -> {
                        val values = arguments(call.arguments)
                        val step = if (call.symbol.owner.parameters[1].type.isInt()) {
                            runtimeCall(LuaRuntimeIntrinsic.FROM_INT, listOf(values.last()))
                        } else values.last()
                        return runtimeCall(LuaRuntimeIntrinsic.STEP, listOf(values.first(), step))
                    }
                    else -> {
                        val bounds = arguments(call.arguments).mapIndexed { index, value ->
                            if (call.symbol.owner.parameters[index].type.isLong()) value
                            else runtimeCall(LuaRuntimeIntrinsic.FROM_INT, listOf(value))
                        }
                        return runtimeCall(
                            LuaRuntimeIntrinsic.RANGE,
                            bounds + listOf(
                                LuaBooleanLiteral(operation == ProgressionOperation.DESCENDING),
                                LuaBooleanLiteral(operation == ProgressionOperation.OPEN_END),
                            ),
                        )
                    }
                }
            }
            if (boxLong && call.symbol in symbols.erasedEquals &&
                call.symbol.owner.dispatchReceiverParameter?.type?.classOrNull == symbols.builtIns.longClass
            ) {
                val values = arguments(call.arguments)
                return objectEquals(listOf(boxLong(values.first()), values.last()), erased = true)
            }
            if (symbols.charOperators[call.symbol] == OperatorNameConventions.EQUALS) {
                val values = arguments(call.arguments)
                val boxed = runtimeCall(LuaRuntimeIntrinsic.BOX_CHAR, listOf(values.first()))
                return objectEquals(listOf(boxed, values.last()), erased = true)
            }
            if (call.symbol == symbols.charFromCode) {
                val code = receiver(call.arguments.single())
                val invalid = LuaBinaryOperation(
                    LuaBinaryOperator.OR,
                    LuaBinaryOperation(LuaBinaryOperator.LT, code, LuaIntegerLiteral(0)),
                    LuaBinaryOperation(LuaBinaryOperator.GT, code, LuaIntegerLiteral(Char.MAX_VALUE.code.toLong())),
                )
                val message = LuaBinaryOperation(LuaBinaryOperator.CONCAT, LuaStringLiteral("Invalid Char code: ".encodeToByteArray()), code)
                failIf(invalid, LuaExceptionClass.ILLEGAL_ARGUMENT, message)
                return code
            }
            if (symbols.charOperators[call.symbol] == OperatorNameConventions.COMPARE_TO) {
                return intrinsics.compareIntegers(receiver(call.arguments[0]), receiver(call.arguments[1]))
            }
            symbols.longConstants[call.symbol]?.let { return longConstant(it) }
            symbols.unsignedConstants[call.symbol]?.let {
                return if (call.type.isULong()) longConstant(it.toLong()) else integerConstant(it)
            }
            // Unsigned values already use the signed storage of their corresponding width.
            if (call.symbol in symbols.unsignedDataGetters) return expression(requireNotNull(call.dispatchReceiver))
            if (call.symbol in symbols.unsignedConversions) return unsignedConversion(call)
            symbols.unsignedOperators[call.symbol]?.let { operator ->
                val kind = symbols.unsignedKinds.getValue(requireNotNull(call.symbol.owner.dispatchReceiverParameter?.type?.classOrNull))
                if (operator == OperatorNameConventions.EQUALS) {
                    val operands = arguments(call.arguments)
                    val boxed = runtimeCall(kind.box, listOf(operands.first()))
                    return runtimeCall(LuaRuntimeIntrinsic.ERASED_EQUALS, listOf(boxed, operands.last()))
                }
                if (operator in OperatorNameConventions.UNSIGNED_CONVERSIONS) return unsignedConversion(call)
                if (kind == LuaUnsignedKind.ULong || call.arguments.any { it?.type?.isULong() == true }) {
                    return longOperation(call, operator, unsigned = true)
                }
                return unsignedOperation(call, operator, kind)
            }
            if (call.symbol == symbols.builtIns.eqeqSymbol &&
                call.arguments.all { it?.type?.classOrNull?.owner?.classId == LuaNativeType.STRING.classId }
            ) {
                return LuaCall(LuaBuiltIns.rawequal, arguments(call.arguments))
            }
            if (call.symbol == symbols.builtIns.eqeqSymbol && call.arguments.all { it?.type?.classOrNull in symbols.unsignedKinds }) {
                val operands = arguments(call.arguments)
                if (call.arguments.first()?.type?.makeNotNull()?.isULong() == true) return runtimeCall(LuaRuntimeIntrinsic.EQUALS, operands)
                return LuaBinaryOperation(LuaBinaryOperator.EQ, operands.first(), operands.last())
            }
            if (call.symbol == symbols.stringToLong || call.symbol == symbols.stringToLongOrNull) {
                val throwing = LuaBooleanLiteral(call.symbol == symbols.stringToLong)
                return runtimeCall(LuaRuntimeIntrinsic.PARSE, arguments(call.arguments) + throwing)
            }
            if (call.symbol == symbols.builtIns.eqeqSymbol && call.arguments.all { it?.type?.classOrNull == symbols.builtIns.longClass }) {
                val operands = arguments(call.arguments)
                if (nativeLong) return LuaBinaryOperation(LuaBinaryOperator.EQ, operands.first(), operands.last())
                return runtimeCall(LuaRuntimeIntrinsic.EQUALS, operands)
            }
            if (call.symbol == symbols.builtIns.eqeqSymbol && call.arguments.first()?.type?.classOrNull in classes.symbols &&
                !call.arguments.first()?.type?.classOrNull.admitsNativeNumbers() &&
                call.arguments.none { it?.isNullConst() == true }
            ) {
                val values = arguments(call.arguments)
                if (!requireNotNull(call.arguments.first()).type.isNullable() && classes.hasOverrides(classes.equalsMethod)) {
                    return LuaCall(temporary(values.first()), listOf(values.last()), classes.equalsMethod.name)
                }
                return objectEquals(values, erased = false)
            }
            if (call.symbol == symbols.builtIns.eqeqSymbol && call.arguments[1]?.type is IrDynamicType) {
                val left = call.arguments[0]?.type?.classOrNull
                val values = arguments(call.arguments)
                return when {
                    left in symbols.unsignedKinds || left == symbols.builtIns.longClass || left == symbols.builtIns.anyClass || left.admitsNativeNumbers() || left == null ->
                        objectEquals(values, erased = true)
                    else -> LuaCall(LuaBuiltIns.rawequal, values)
                }
            }
            // DataClassMembersGenerator uses structural equality for floating fields.
            // Source-level IEEE comparisons have distinct built-in symbols.
            if (call.symbol == symbols.builtIns.eqeqSymbol && call.arguments.all { it?.type?.classOrNull in symbols.floatingClasses }) {
                return runtimeCall(LuaRuntimeIntrinsic.ERASED_EQUALS, arguments(call.arguments))
            }
            if (call.dispatchReceiver != null && call.dispatchReceiver?.type?.classOrNull.admitsNativeNumbers() && call.superQualifierSymbol == null) {
                when {
                    call.symbol.owner.isEquals() -> return objectEquals(arguments(call.arguments), erased = true)
                    call.symbol.owner.isHashCode() -> return erasedHashCode(receiver(call.dispatchReceiver))
                    call.symbol.owner.isToString() -> return kotlinText(receiver(call.dispatchReceiver))
                }
            }
            // Callable fake overrides can resolve to a common metadata stub of Any.
            if (call.superQualifierSymbol == null && call.dispatchReceiver?.type?.classOrNull !in classes.symbols &&
                (call.symbol.owner.isEquals() || call.symbol.owner.isHashCode())
            ) {
                val type = call.symbol.owner.dispatchReceiverParameter?.type
                if (type != null && (type.isAny() || type.isCallableType())) {
                    if (call.symbol.owner.isHashCode()) return erasedHashCode(receiver(call.dispatchReceiver))
                    return objectEquals(arguments(call.arguments), erased = true)
                }
            }
            val structural = call.symbol == symbols.builtIns.eqeqSymbol &&
                    call.arguments.none { it?.isNullConst() == true } && call.arguments.any {
                        it?.type?.classOrNull == symbols.builtIns.anyClass || it?.type?.classOrNull.admitsNativeNumbers() ||
                                it?.type?.classifierOrNull is IrTypeParameterSymbol || it?.type?.isCallableType() == true
                    }
            val explicit = call.symbol in symbols.erasedEquals && call.superQualifierSymbol == null &&
                    call.dispatchReceiver?.type?.classOrNull !in classes.symbols
            if (structural || explicit) return objectEquals(arguments(call.arguments), erased = true)
            if (call.superQualifierSymbol != null && (call.symbol.owner.resolveFakeOverride()?.parent as? IrClass)?.classId == StandardClassIds.Enum) {
                if (call.symbol.owner.isToString()) return LuaIndex(receiver(call.dispatchReceiver), classes.enumName)
                if (call.symbol.owner.isHashCode()) return LuaCall(runtime.identityHashCode, arguments(call.arguments))
            }
            if (call.symbol == symbols.nullableToString ||
                call.symbol.owner.isToString() && call.dispatchReceiver != null && classes.method(call) == null
            ) {
                val argument = requireNotNull(call.arguments.single())
                if (call.superQualifierSymbol != null) {
                    return stringFromBytes(LuaCall(runtime.objectToString, listOf(expression(argument))))
                }
                return renderText(ordinaryArgument(argument), argument.type)
            }
            if (call.symbol.owner.isHashCode() && call.dispatchReceiver?.type?.classOrNull in classes.symbols &&
                call.symbol.owner.resolveFakeOverride()?.parent == symbols.builtIns.anyClass.owner
            ) {
                val value = receiver(call.dispatchReceiver)
                if (call.superQualifierSymbol != null) return LuaCall(runtime.identityHashCode, listOf(value))
                return LuaCall(value, emptyList(), classes.hashMethod.name)
            }
            if (call.symbol in symbols.scalarHashCodes || call.symbol == symbols.nullableHashCode) {
                return erasedHashCode(receiver(call.arguments.single()))
            }
            when (call.symbol) {
                symbols.builtIns.dataClassArrayMemberHashCodeSymbol -> return dataClassArrayMember(call, hash = true)
                symbols.builtIns.dataClassArrayMemberToStringSymbol -> return dataClassArrayMember(call, hash = false)
            }
            intrinsics.longComparisons[call.symbol]?.let { op ->
                return LuaBinaryOperation(op, runtimeCall(LuaRuntimeIntrinsic.COMPARE, arguments(call.arguments)), LuaIntegerLiteral(0))
            }
            numberConversions[call.symbol]?.let { target ->
                val self = receiver(call.dispatchReceiver)
                val scalar = numberConversion(self, target)
                val method = classes.method(call) ?: return scalar
                val custom = classes.instanceCheck((localRuntime ?: runtime).isInstance, self, numberClass)
                val invoke = LuaCall(self, emptyList(), requireNotNull(method.name))
                // All conversion results are truthy, including zero.
                return LuaBinaryOperation(LuaBinaryOperator.OR, LuaBinaryOperation(LuaBinaryOperator.AND, custom, invoke), scalar)
            }
            symbols.longOperators[call.symbol]?.let { return longOperation(call, it) }
            symbols.floatingConstants[call.symbol]?.let { return intrinsics.floatingConstant(it) }
            symbols.floatingPredicates[call.symbol]?.let { predicate ->
                return intrinsics.floatingPredicate(predicate, receiver(call.arguments.single()))
            }
            when (symbols.floatingOperators[call.symbol]) {
                OperatorNameConventions.COMPARE_TO -> return LuaCall((localRuntime ?: runtime).compareNumbers, arguments(call.arguments))
                OperatorNameConventions.TO_INT -> return LuaCall((localRuntime ?: runtime).numberToInt, arguments(call.arguments))
            }
            when (val operator = symbols.integerOperators[call.symbol]) {
                OperatorNameConventions.DIV, OperatorNameConventions.REM -> {
                    val left = receiver(call.arguments[0])
                    val right = receiver(call.arguments[1])
                    val divisor = (call.arguments[1] as? IrConst)?.value as? Number
                    if (integerDivisionCheck && (divisor == null || divisor.toInt() == 0)) {
                        divisionCheck(LuaBinaryOperation(LuaBinaryOperator.EQ, right, LuaIntegerLiteral(0)))
                    }
                    return intrinsics.divideInt(left, right, remainder = operator == OperatorNameConventions.REM)
                }
                OperatorNameConventions.TIMES -> {
                    if (integerWidth == 64 || intrinsics.canMultiplyDirectly(call)) {
                        val operands = arguments(call.arguments)
                        return intrinsics.directProduct(operands[0], operands[1])
                    }
                    return intrinsics.multiplyInt(receiver(call.arguments[0]), receiver(call.arguments[1]))
                }
                OperatorNameConventions.COMPARE_TO -> return intrinsics.compareIntegers(receiver(call.arguments[0]), receiver(call.arguments[1]))
            }
            val booleanOperator = when (symbols.booleanOperators[call.symbol]) {
                OperatorNameConventions.AND -> LuaBinaryOperator.AND
                OperatorNameConventions.OR -> LuaBinaryOperator.OR
                OperatorNameConventions.XOR -> LuaBinaryOperator.NEQ
                else -> null
            }
            if (booleanOperator != null) {
                // Kotlin's infix functions evaluate both operands before Lua can short-circuit.
                return LuaBinaryOperation(booleanOperator, receiver(call.arguments[0]), receiver(call.arguments[1]))
            }
            when (call.symbol) {
                symbols.builtIns.intAndSymbol, symbols.intOr, symbols.builtIns.intXorSymbol -> {
                    val left = receiver(call.arguments[0])
                    val right = receiver(call.arguments[1])
                    return intrinsics.bitwise(call.symbol, left, right, localRuntime ?: runtime)
                }
                in symbols.arrayFactories -> return arrayOfElements(call)
                symbols.builtIns.arrayOfNulls -> return newArray(receiver(call.arguments.single()))
                in symbols.unsignedArrayStorage -> return arrayView(requireNotNull(call.dispatchReceiver), call.type.arrayKind())
                in symbols.arraySizes -> return arrays.length(receiver(call.dispatchReceiver))
                in symbols.arrayGets -> return arrayAccess(call)
                in symbols.arrayIterators -> return arrayIterator(call)
                symbols.builtIns.checkNotNullSymbol -> return checkedNotNull(call.arguments.single())
            }
            if (symbols.isUnsignedArrayMember(call.symbol.owner)) {
                if (call.symbol.owner.isHashCode()) return erasedHashCode(receiver(call.dispatchReceiver))
                symbols.unsignedArrayMembers[call.symbol.owner.name]?.let { intrinsic ->
                    // LuaBoxingLowering already adapts contains to the erased Collection contract.
                    return runtimeCall(intrinsic, call.arguments.map { receiver(it) })
                }
            }
            classes.directField(call.symbol)?.let { return LuaIndex(receiver(call.dispatchReceiver), it) }
            classCall(call)?.let { return it }
            val name = names[call.symbol]
            if (name != null) return functionCall(call, name)
            return intrinsics.translate(call, arguments(call.arguments)) ?: unsupported("call to ${call.symbol.owner.name}")
        }

        // As in InitializersLowering, splice field initializers and init blocks in declaration order.
        private fun MutableList<LuaStatement>.initialize(klass: IrClass) {
            val self = locals.getValue(requireNotNull(klass.thisReceiver).symbol)
            for (member in klass.declarations) {
                val field = when (member) {
                    is IrProperty -> member.backingField ?: continue
                    is IrField -> member // Includes interface delegation storage.
                    is IrAnonymousInitializer -> {
                        loops.analyze(member.body)
                        addAll(block(member.body.statements).statements)
                        continue
                    }
                    else -> continue
                }
                if (field.isStatic) continue
                val initializer = field.initializer ?: continue
                loops.analyze(initializer)
                add(LuaIndexAssignment(LuaIndex(self, classes.field(field.symbol)), expression(initializer.expression)))
            }
        }

        // Direct loops and membership consume the operands before this point.
        // Escaping ranges use the same stdlib classes as explicit constructor calls.
        private fun MutableList<LuaStatement>.primitiveRange(call: IrCall): LuaExpression? {
            val callee = call.symbol.owner
            val exclusive = when (callee.name) {
                OperatorNameConventions.RANGE_TO -> false
                OperatorNameConventions.RANGE_UNTIL -> true
                else -> return null
            }
            // Keep unsigned ranges as their actual classifiers. They can escape
            // into a library call, which must see unsigned first/last and iterator.
            val unsigned = symbols.unsignedKinds[callee.dispatchReceiverParameter?.type?.classOrNull]
            if (unsigned != null && callee.parent == callee.dispatchReceiverParameter?.type?.classOrNull?.owner) {
                val factory = if (unsigned == LuaUnsignedKind.ULong) LuaRuntimeIntrinsic.ULONG_RANGE else LuaRuntimeIntrinsic.UINT_RANGE
                val bounds = arguments(call.arguments).map { if (unsigned.width < 32) magnitude(it, unsigned) else it }
                return runtimeCall(factory, bounds + LuaBooleanLiteral(exclusive))
            }
            when (callee.parent) {
                symbols.builtIns.byteClass.owner, symbols.builtIns.shortClass.owner,
                symbols.builtIns.intClass.owner, symbols.builtIns.charClass.owner -> Unit
                else -> return null
            }
            val klass = call.type.classOrNull?.owner ?: return null
            val minimum = when (klass.classId) {
                StandardClassIds.CharRange -> 0
                StandardClassIds.IntRange -> Int.MIN_VALUE
                else -> return null
            }
            if (klass.symbol !in classes.symbols) return null
            val first = receiver(call.arguments[0])
            val bound = receiver(call.arguments[1])
            val constructor = classes.classValue(klass)
            if (!exclusive) return LuaCall(constructor, listOf(first, bound))

            // The predecessor of MIN_VALUE cannot be represented.
            val atMinimum = LuaBinaryOperation(LuaBinaryOperator.EQ, bound, integerConstant(minimum))
            val empty = LuaCall(constructor, listOf(LuaIntegerLiteral(1), LuaIntegerLiteral(0)))
            val last = LuaBinaryOperation(LuaBinaryOperator.SUB, bound, LuaIntegerLiteral(1))
            return LuaBinaryOperation(
                LuaBinaryOperator.OR,
                LuaBinaryOperation(LuaBinaryOperator.AND, atMinimum, empty),
                LuaCall(constructor, listOf(first, last)),
            )
        }

        private fun MutableList<LuaStatement>.arrayView(source: IrExpression, target: LuaArrayKind): LuaCall =
            runtimeCall(LuaRuntimeIntrinsic.ARRAY_VIEW, listOf(receiver(source), arrays.metatable(target)))

        private fun MutableList<LuaStatement>.construct(call: IrConstructorCall): LuaExpression {
            val constructor = call.symbol.owner
            if (constructor.constructedClass.symbol == symbols.builtIns.anyClass) return classes.newAny()
            val kind = symbols.arrayKinds[constructor.constructedClass.symbol]
            if (kind != null && kind != LuaArrayKind.GENERIC) {
                if (symbols.isUnsignedArrayView(call)) return arrayView(requireNotNull(call.arguments.single()), kind)
                val size = receiver(call.arguments.single())
                return newArray(size, kind, zeroFill = call.origin != LuaStatementOrigin.ARRAY_INITIALIZATION)
            }
            val args = arguments(call.arguments, constructor.parameters)
            classes.constructor(call.symbol)?.let { return LuaCall(it, args) }

            // Secondary and non-public constructors do not make the class table callable.
            val self = temporary(classes.allocate(constructor.constructedClass))
            val init = temporary(classes.initializer(call.symbol))
            add(LuaCallStatement(LuaCall(init, listOf(self) + args)))
            return self
        }

        private fun erasedHashCode(value: LuaName): LuaCall =
            runtimeCall(LuaRuntimeIntrinsic.ERASED_HASH_CODE, listOf(value, runtime.tableHashCode))

        // Generated array members are shallow. Iterate over the logical length even when the last element is null.
        private fun MutableList<LuaStatement>.dataClassArrayMember(call: IrCall, hash: Boolean): LuaExpression {
            val array = receiver(call.arguments.single())
            val result = temporary(if (hash) LuaIntegerLiteral(0) else stringLiteral(LuaStringLiteral("null".encodeToByteArray()), false))
            val slot = freshName()
            val element = arrays.slot(array, slot)
            val statements = mutableListOf<LuaStatement>()
            fun traverse(vararg body: LuaStatement) {
                statements += LuaNumericFor(slot, LuaIntegerLiteral(1), arrays.length(array), null, LuaBlock(body.toList()))
            }
            if (hash) {
                statements += LuaAssignment(result, LuaIntegerLiteral(1))
                val value = freshName()
                val product = LuaBinaryOperation(LuaBinaryOperator.MUL, result, LuaIntegerLiteral(31))
                val next = LuaBinaryOperation(LuaBinaryOperator.ADD, product, erasedHashCode(value))
                traverse(LuaLocalVariable(value, element), LuaAssignment(result, intrinsics.normalizeInt(next)))
            } else {
                val parts = statements.temporary(LuaTableLiteral(emptyList()))
                // Join UTF-16 units directly so isolated surrogates survive array rendering.
                fun separator(text: String) = LuaStringLiteral(if (stringClass == null) text.encodeToByteArray() else utf16Bytes(text))
                val text = if (call.arguments.single()?.type?.classOrNull == symbols.builtIns.charArray) {
                    runtimeCall(LuaRuntimeIntrinsic.CHAR_TO_STRING, listOf(element))
                } else kotlinText(element)
                val bytes = if (stringClass == null) text else runtimeCall(LuaRuntimeIntrinsic.WIDE_BYTES, listOf(text))
                traverse(LuaIndexAssignment(LuaIndex(parts, slot), bytes))
                val joined = LuaCall(LuaName("concat"), listOf(parts, separator(", ")), qualifier = LuaName("table"))
                val pieces = listOf(separator("["), joined, separator("]"))
                val rendered = pieces.reduceRight { left, right -> LuaBinaryOperation(LuaBinaryOperator.CONCAT, left, right) }
                statements += LuaAssignment(result, if (stringClass == null) rendered else runtimeCall(LuaRuntimeIntrinsic.COMPACT_STRING, listOf(rendered)))
            }
            add(LuaIf(LuaBinaryOperation(LuaBinaryOperator.NEQ, array, LuaNilLiteral), LuaBlock(statements)))
            return result
        }

        private fun MutableList<LuaStatement>.fieldAccess(access: IrFieldAccessExpression): LuaIndex {
            val owner = access.symbol.owner.parent
            if (access.receiver == null && owner is IrClass) {
                if (function.parent != owner) fileInitializers.guard(owner)?.let { add(LuaCallStatement(it)) }
                return LuaIndex(classes.classValue(owner), classes.field(access.symbol))
            }
            val slot = topLevelFields[access.symbol] ?: return LuaIndex(receiver(access.receiver), classes.field(access.symbol))
            // A member can probe a top-level lateinit field directly, bypassing the getter.
            val file = access.symbol.owner.parent
            if (file != function.parent) {
                fileInitializers.guard(file)?.let { add(LuaCallStatement(it)) }
            }
            return slot
        }

        private fun MutableList<LuaStatement>.receiver(value: IrExpression?): LuaName {
            val result = expression(value ?: unsupported("missing receiver"))
            return if (result is LuaName && value.isPure(anyVariable = false)) result else temporary(result)
        }

        private fun MutableList<LuaStatement>.classCall(call: IrCall): LuaCall? {
            classes.staticFunction(call.symbol)?.let { target ->
                return LuaCall(temporary(target), arguments(call.arguments, call.symbol.owner.parameters))
            }
            val method = classes.method(call) ?: return null
            val self = receiver(call.dispatchReceiver)
            val args = arguments(call.arguments.drop(1), call.symbol.owner.parameters.drop(1), self)
            // Statically selected bodies still receive the actual receiver.
            if (call.superQualifierSymbol != null || method.isStaticallyBound) {
                val target = classes.implementation(call.symbol)
                val callee = if (target is LuaName) target else temporary(target)
                return LuaCall(callee, listOf(self) + args)
            }
            // Comparable receivers can also be native numbers and booleans, or erased primitive boxes.
            if ((call.symbol.owner.parent as? IrClass)?.classId == StandardClassIds.Comparable && method == classes.compareMethod) {
                val operands = listOf(self) + args
                val fallback = runtimeCall(LuaRuntimeIntrinsic.ERASED_COMPARE_TO, operands)
                val target = temporary(classes.lookup(self, method, fallback.callee))
                return LuaCall(target, operands)
            }
            if (method.name != null) return LuaCall(self, args, method.name)
            // Non-identifiers and Lua keywords cannot appear after a colon.
            val callee = temporary(LuaIndex(self, method.key))
            return LuaCall(callee, listOf(self) + args)
        }

        private fun MutableList<LuaStatement>.functionCall(call: IrCall, name: LuaName): LuaCall {
            emit(call.symbol.owner)
            return LuaCall(name, arguments(call.arguments, call.symbol.owner.parameters))
        }

        private fun MutableList<LuaStatement>.temporary(value: LuaExpression): LuaName =
            freshName().also { add(LuaLocalVariable(it, value)) }

        // As in K/JS, FIR-to-IR selects dynamic operations from the left operand.
        // Use ordinary arguments so each operand supplies exactly one value.
        private fun MutableList<LuaStatement>.dynamicOperation(value: IrDynamicOperatorExpression): LuaExpression {
            // A dynamic equals(self, other) call can arrive as EQEQ on the member.
            // A real comparison (including t.equals == f) always has Boolean type.
            if (value.operator == IrDynamicOperator.EQEQ && value.type is IrDynamicType &&
                (value.receiver as? IrDynamicMemberExpression)?.memberName == OperatorNameConventions.EQUALS.asString()
            ) return dynamicCall(value)
            if (value.operator.isAssignmentOperator) return dynamicUpdate(value)
            when (value.operator) {
                IrDynamicOperator.EXCL -> return LuaUnaryOperation(LuaUnaryOperator.NOT, expression(value.receiver))
                IrDynamicOperator.ANDAND -> return shortCircuit(LuaBinaryOperator.AND, value.receiver, value.arguments.single())
                IrDynamicOperator.OROR -> return shortCircuit(LuaBinaryOperator.OR, value.receiver, value.arguments.single())
                else -> Unit
            }
            val operands = arguments(listOf(value.receiver) + value.arguments)
            val operator = when (value.operator) {
                IrDynamicOperator.UNARY_MINUS -> return LuaUnaryOperation(LuaUnaryOperator.NEGATE, operands.single())
                IrDynamicOperator.BINARY_PLUS -> LuaBinaryOperator.ADD
                IrDynamicOperator.BINARY_MINUS -> LuaBinaryOperator.SUB
                IrDynamicOperator.MUL -> LuaBinaryOperator.MUL
                IrDynamicOperator.DIV -> LuaBinaryOperator.DIV
                IrDynamicOperator.MOD -> LuaBinaryOperator.MOD
                IrDynamicOperator.EQEQ -> LuaBinaryOperator.EQ
                IrDynamicOperator.EXCLEQ -> LuaBinaryOperator.NEQ
                IrDynamicOperator.LT -> LuaBinaryOperator.LT
                IrDynamicOperator.LE -> LuaBinaryOperator.LE
                IrDynamicOperator.GT -> LuaBinaryOperator.GT
                IrDynamicOperator.GE -> LuaBinaryOperator.GE
                IrDynamicOperator.EQEQEQ -> return LuaCall(LuaBuiltIns.rawequal, operands)
                IrDynamicOperator.EXCLEQEQ -> return LuaUnaryOperation(LuaUnaryOperator.NOT, LuaCall(LuaBuiltIns.rawequal, operands))
                else -> unsupported("dynamic operator ${value.operator}")
            }
            return LuaBinaryOperation(operator, operands[0], operands[1])
        }

        private fun MutableList<LuaStatement>.dynamicUpdate(value: IrDynamicOperatorExpression): LuaName {
            val operator = when (value.operator) {
                IrDynamicOperator.PLUSEQ, IrDynamicOperator.PREFIX_INCREMENT, IrDynamicOperator.POSTFIX_INCREMENT -> LuaBinaryOperator.ADD
                IrDynamicOperator.MINUSEQ, IrDynamicOperator.PREFIX_DECREMENT, IrDynamicOperator.POSTFIX_DECREMENT -> LuaBinaryOperator.SUB
                IrDynamicOperator.MULEQ -> LuaBinaryOperator.MUL
                IrDynamicOperator.DIVEQ -> LuaBinaryOperator.DIV
                IrDynamicOperator.MODEQ -> LuaBinaryOperator.MOD
                else -> unsupported("dynamic update ${value.operator}")
            }
            val target = when (val access = value.receiver) {
                is IrGetValue -> valueName(access.symbol)
                else -> dynamicIndex(access, forWrite = true)
            }
            // Read before the RHS. Both __index and __newindex can run user code,
            // so neither prefix nor postfix can recover its result by reading again.
            val old = temporary(target)
            val right = if (value.arguments.isEmpty()) LuaIntegerLiteral(1) else ordinaryArgument(value.arguments.single())
            val updated = temporary(LuaBinaryOperation(operator, old, right))
            when (target) {
                is LuaName -> add(LuaAssignment(target, updated))
                is LuaIndex -> add(LuaIndexAssignment(target, updated))
                else -> unsupported("dynamic assignment target")
            }
            return when (value.operator) {
                IrDynamicOperator.POSTFIX_INCREMENT, IrDynamicOperator.POSTFIX_DECREMENT -> old
                else -> updated
            }
        }

        // Keep the destination as an index, without reading it. The right-hand side
        // can emit statements that change either the receiver or the computed key.
        private fun MutableList<LuaStatement>.dynamicIndex(access: IrExpression, forWrite: Boolean = false): LuaIndex {
            return when (access) {
                is IrDynamicMemberExpression -> {
                    val receiver = temporary(expression(access.receiver))
                    LuaIndex(receiver, LuaStringLiteral(access.memberName.encodeToByteArray()))
                }
                is IrDynamicOperatorExpression -> {
                    if (access.operator != IrDynamicOperator.ARRAY_ACCESS) unsupported("dynamic assignment target")
                    val receiver = temporary(expression(access.receiver))
                    val key = access.arguments.singleOrNull() ?: unsupported("dynamic index arity")
                    val index = expression(key)
                    LuaIndex(receiver, if (forWrite && key !is IrConst) temporary(index) else index)
                }
                else -> unsupported("dynamic assignment target")
            }
        }

        private fun MutableList<LuaStatement>.dynamicCall(call: IrDynamicOperatorExpression): LuaCall {
            // Resolve the callable before evaluating arguments. A dynamic lookup never binds self.
            val callee = temporary(expression(call.receiver))
            return nativeCall(callee, call.arguments)
        }

        private fun MutableList<LuaStatement>.nativeCall(callee: LuaName, args: List<IrVarargElement>): LuaCall {
            val firstSpread = args.indexOfFirst { it.spreadOperand() != null }
            if (firstSpread < 0) return LuaCall(callee, arguments(args.map { it as IrExpression }))

            // Only a final open result list can pass through without a counted buffer.
            if (firstSpread == args.lastIndex) {
                val producer = requireNotNull(args.last().spreadOperand())
                if (producer.type is IrDynamicType && producer !is IrWhen && producer !is IrBlock) {
                    val prefix = args.dropLast(1).map { temporary(ordinaryArgument(it as IrExpression)) }
                    return LuaCall(callee, prefix + expression(producer))
                }
            }
            val buffer = LuaArgumentBuffer(arrays, ::freshName)
            buffer.declare(this)
            for (argument in args) {
                val spread = argument.spreadOperand()
                if (spread != null) appendSpread(buffer, spread)
                else addAll(buffer.append(ordinaryArgument(argument as IrExpression)))
            }
            return LuaCall(callee, listOf(runtime.unpack(buffer.values, buffer.size)))
        }

        private fun IrVarargElement.spreadOperand(): IrExpression? = when {
            this is IrComposite && origin == LuaStatementOrigin.DYNAMIC_SPREAD -> statements.single() as IrExpression
            this is IrSpreadElement -> expression.spreadValue()
            else -> null
        }

        private fun IrExpression.spreadValue(): IrExpression =
            if (this is IrTypeOperatorCall && operator == IrTypeOperator.IMPLICIT_DYNAMIC_CAST) argument else this

        private fun MutableList<LuaStatement>.appendSpread(
            buffer: LuaArgumentBuffer,
            operand: IrExpression,
            kind: LuaArrayKind? = null,
        ) {
            // FIR may adapt a dynamic spread to the vararg array type. Only an explicit
            // spread restores the open result list of the original dynamic expression.
            val value = operand.spreadValue()
            when {
                value.type is IrDynamicType -> consumeResults(value) {
                    val packed = arrays.packResults(it)
                    if (kind == LuaArrayKind.FLOAT) {
                        // Unlike an existing FloatArray, native results have not yet been rounded.
                        val results = temporary(packed)
                        add(buffer.appendArray(results) { element -> storedElement(kind, element) })
                    } else {
                        val helper = appendResults ?: unsupported("missing appendResults. Supply the Lua runtime KLIB with -libraries")
                        emit(helper.owner)
                        add(buffer.appendResults(names.getValue(helper), packed))
                    }
                    null
                }
                symbols.isSupportedArray(value.type.classOrNull) -> {
                    val array = receiver(value)
                    add(buffer.appendArray(array))
                }
                else -> unsupported("spread operand")
            }
        }

        private fun MutableList<LuaStatement>.ordinaryArgument(value: IrExpression): LuaExpression {
            val result = expression(value)
            // KL-016: even the final ordinary argument occupies exactly one position.
            return if (value.type is IrDynamicType && result is LuaCall) LuaSingleResult(result) else result
        }

        private fun IrValueParameter.defaultSource(): IrValueParameter? {
            if (defaultValue != null) return this
            val owner = parent as? IrSimpleFunction ?: return null
            return owner.allOverridden().firstNotNullOfOrNull { base ->
                base.parameters[indexInParameters].takeIf { it.defaultValue != null }
            }
        }

        private fun MutableList<LuaStatement>.arguments(
            arguments: List<IrExpression?>,
            parameters: List<IrValueParameter> = emptyList(),
            dispatchReceiver: LuaName? = null,
        ): List<LuaExpression> {
            // A wide fixed-arity call can exhaust both the local and register limits.
            // Evaluate into numbered slots in order. The explicit end keeps trailing nils.
            if (arguments.size > MAX_LOCALS && null !in arguments) {
                val values = temporary(LuaEmptyTable)
                arguments.forEachIndexed { index, argument ->
                    val body = mutableListOf<LuaStatement>()
                    val value = body.ordinaryArgument(requireNotNull(argument))
                    val store = LuaIndexAssignment(LuaIndex(values, LuaIntegerLiteral(index + 1L)), value)
                    add(if (body.isEmpty()) store else LuaDo(LuaBlock(body + store)))
                }
                return listOf(runtime.unpack(values, LuaIntegerLiteral(arguments.size.toLong())))
            }
            if (null in arguments) {
                // FIR has already reordered named arguments with temporaries. Freeze
                // all supplied values before evaluating defaults in parameter order.
                // Scalar literals need no provider or local, even when a later default reads them.
                // Keep allocating constants (String and boxed Long) evaluated exactly once.
                fun scalar(argument: IrExpression?): LuaExpression? {
                    if (argument !is IrConst || argument.value is String || argument.value is Long) return null
                    return constant(argument)
                }
                val values = arguments.map { it?.let { scalar(it) ?: temporary(ordinaryArgument(it)) } }
                val resolved = mutableListOf<LuaExpression>()
                for ((index, value) in values.withIndex()) {
                    if (value != null) {
                        resolved += value
                        continue
                    }
                    val parameter = parameters.getOrNull(index) ?: unsupported("omitted argument")
                    val source = parameter.defaultSource()
                    resolved += when {
                        source == null && parameter.varargElementType != null -> packVararg(emptyList(), parameter.type.arrayKind())
                        source == null -> unsupported("omitted argument")
                        else -> scalar(source.defaultValue?.expression)
                            ?: temporary(LuaCall(defaultProvider(source), listOfNotNull(dispatchReceiver) + resolved))
                    }
                }
                return resolved
            }
            val lastEffect = arguments.indexOfLast { !it.isPure(anyVariable = true) }
            return arguments.mapIndexed { index, argument ->
                requireNotNull(argument)
                val start = size
                val value = ordinaryArgument(argument)
                // Later arguments can emit statements that mutate an earlier argument's source.
                if (index < lastEffect && !argument.isPure(anyVariable = false)) {
                    // Only the argument result must stay live across the remaining arguments.
                    // Keep inlined loops and their temporaries in a lexical scope.
                    val emitted = subList(start, size)
                    if (emitted.none { it is LuaLocalVariable }) return@mapIndexed temporary(value)
                    val result = freshName()
                    val body = LuaBlock(emitted + LuaAssignment(result, value))
                    emitted.clear()
                    add(LuaLocalVariable(result, LuaNilLiteral))
                    add(LuaDo(body))
                    result
                } else value
            }
        }
    }

    private fun unitValue(): LuaCall = runtimeCall(LuaRuntimeIntrinsic.UNIT_VALUE, emptyList())

    private fun runtimeFunction(intrinsic: LuaRuntimeIntrinsic): LuaName {
        val symbol = runtimeFunctions[intrinsic]
            ?: unsupported("missing ${intrinsic.functionName}. Supply the Lua runtime KLIB with -libraries")
        emit(symbol.owner)
        return names.getValue(symbol)
    }

    private fun runtimeCall(intrinsic: LuaRuntimeIntrinsic, arguments: List<LuaExpression>): LuaCall {
        val callee = runtimeFunction(intrinsic)
        if (!nativeLong) return LuaCall(callee, arguments)
        // The shared KLIB keeps explicit KLong parameters for the portable
        // algorithms. Adapt only those parameters and results at the call.
        val carrier = runtimeFunctions[LuaRuntimeIntrinsic.FROM_BITS]?.owner?.returnType?.classOrNull
            ?: return LuaCall(callee, arguments)
        val symbol = runtimeFunctions.getValue(intrinsic)
        val adapted = arguments.mapIndexed { index, argument ->
            if (symbol.owner.parameters[index].type.classOrNull == carrier) boxLong(argument) else argument
        }
        val result = LuaCall(callee, adapted)
        return if (symbol.owner.returnType.classOrNull == carrier) unboxLong(result) else result
    }

    private val longStorage by lazy {
        val factory = runtimeFunctions[LuaRuntimeIntrinsic.FROM_BITS]?.owner
            ?: unsupported("missing KLong. Supply the Lua runtime KLIB with -libraries")
        emit(factory)
        val properties = requireNotNull(factory.returnType.classOrNull).owner.declarations.filterIsInstance<IrProperty>()
        fun key(name: String) = classes.field(requireNotNull(properties.single { it.name.asString() == name }.backingField).symbol)
        LuaLongStorage(names.getValue(factory.symbol), key("low"), key("high")).also {
            for (definition in it.declarations) {
                statements += definition
                record(factory, definition)
            }
        }
    }

    private fun boxLong(value: LuaExpression): LuaCall = LuaCall(longStorage.box, listOf(value))
    private fun unboxLong(value: LuaExpression): LuaCall = LuaCall(longStorage.unbox, listOf(value))

    private fun longConstant(value: Long): LuaExpression =
        if (nativeLong) LuaLongStorage.constant(value, ::integerConstant)
        else runtimeCall(LuaRuntimeIntrinsic.FROM_BITS, listOf(integerConstant(value.toInt()), integerConstant((value shr 32).toInt())))

    private fun integerConstant(value: Int): LuaExpression =
        when {
            value == Int.MIN_VALUE && target == LuaTarget.LUA_5_3 ->
                LuaBinaryOperation(LuaBinaryOperator.SUB, integerConstant(-Int.MAX_VALUE), LuaIntegerLiteral(1))
            value < 0 -> LuaUnaryOperation(LuaUnaryOperator.NEGATE, LuaIntegerLiteral(-value.toLong()))
            else -> LuaIntegerLiteral(value.toLong())
        }

    private fun nativeString(value: LuaExpression): LuaExpression =
        if (stringClass == null) value else runtimeCall(LuaRuntimeIntrinsic.NATIVE_STRING, listOf(value))

    private fun stringFromBytes(bytes: LuaExpression): LuaExpression =
        if (stringClass == null) bytes else runtimeCall(LuaRuntimeIntrinsic.STRING_FROM_UTF8, listOf(bytes))

    private fun stringLiteral(bytes: LuaExpression, wide: Boolean): LuaExpression =
        if (stringClass == null) bytes else runtimeCall(LuaRuntimeIntrinsic.STRING_LITERAL, listOf(bytes, LuaBooleanLiteral(wide)))

    // Charset encoders replace isolated surrogates. Copy each code unit verbatim.
    private fun utf16Bytes(text: String): ByteArray = ByteArray(text.length * 2) { index ->
        (text[index / 2].code ushr ((index % 2) * 8)).toByte()
    }

    private fun constant(value: IrConst): LuaExpression = when (val literal = value.value) {
        null -> LuaNilLiteral
        is Boolean -> LuaBooleanLiteral(literal)
        is Char -> integerConstant(literal.code)
        // Share IR constants at link time. Runtime-created strings retain their own identity.
        is String -> if (stringClass == null) LuaStringLiteral(literal.encodeToByteArray()) else stringConstants.getOrPut(literal) {
            val wide = literal.any { it.code >= 128 }
            val bytes = if (wide) utf16Bytes(literal) else literal.encodeToByteArray()
            val initializer = stringLiteral(LuaStringLiteral(bytes), wide)
            val name = LuaName("s${stringConstants.size}")
            LuaAssignment(name, initializer)
        }.name
        // Match K/JS IrElementToJsExpressionTransformer.toDoubleConst for scalar Float literals.
        is Float -> intrinsics.floatingConstant(if (literal.isFinite()) literal.toString().toDouble() else literal.toDouble())
        is Double -> intrinsics.floatingConstant(literal)
        is Byte, is Short, is Int -> integerConstant((literal as Number).toInt())
        is Long -> longConstant(literal)
        else -> unsupported("constant")
    }
}

internal fun unsupported(feature: String): Nothing = throw LuaCodegenException("Unsupported Kotlin/Lua $feature")
