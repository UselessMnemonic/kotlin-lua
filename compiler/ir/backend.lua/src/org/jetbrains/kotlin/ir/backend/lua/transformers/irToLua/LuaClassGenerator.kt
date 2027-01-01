/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.transformers.irToLua

import org.jetbrains.kotlin.descriptors.ClassKind
import org.jetbrains.kotlin.descriptors.DescriptorVisibilities
import org.jetbrains.kotlin.descriptors.Modality
import org.jetbrains.kotlin.ir.backend.lua.lower.LUA_PROPERTY_INITIALIZER
import org.jetbrains.kotlin.ir.backend.lua.runtime.LuaBuiltIns
import org.jetbrains.kotlin.ir.backend.lua.runtime.LuaRuntime
import org.jetbrains.kotlin.ir.backend.lua.runtime.LuaExceptionClass
import org.jetbrains.kotlin.ir.declarations.*
import org.jetbrains.kotlin.ir.expressions.IrCall
import org.jetbrains.kotlin.ir.symbols.*
import org.jetbrains.kotlin.ir.types.classOrNull
import org.jetbrains.kotlin.ir.types.isAny
import org.jetbrains.kotlin.ir.util.classId
import org.jetbrains.kotlin.ir.util.constructedClass
import org.jetbrains.kotlin.ir.util.functions
import org.jetbrains.kotlin.ir.util.isAnnotationClass
import org.jetbrains.kotlin.ir.util.isEnumEntry
import org.jetbrains.kotlin.ir.util.isEnumClass
import org.jetbrains.kotlin.ir.util.hasAnnotation
import org.jetbrains.kotlin.ir.util.isEquals
import org.jetbrains.kotlin.ir.util.isFunction
import org.jetbrains.kotlin.ir.util.isSuspendFunction
import org.jetbrains.kotlin.ir.util.isHashCode
import org.jetbrains.kotlin.ir.util.isSubclassOf
import org.jetbrains.kotlin.ir.util.isToString
import org.jetbrains.kotlin.ir.util.primaryConstructor
import org.jetbrains.kotlin.ir.util.resolveFakeOverride
import org.jetbrains.kotlin.ir.util.resolveFakeOverrideMaybeAbstract
import org.jetbrains.kotlin.lua.ast.*
import org.jetbrains.kotlin.name.ClassId
import org.jetbrains.kotlin.name.Name
import org.jetbrains.kotlin.name.StandardClassIds
import org.jetbrains.kotlin.util.OperatorNameConventions

private fun LuaName.member(name: String): LuaIndex = LuaIndex(this, LuaStringLiteral(name.encodeToByteArray()))

/** Allocate class identities before emitting any bodies, including mutually recursive references. */
@OptIn(UnsafeDuringIrConstructionAPI::class)
internal class LuaClassGenerator(
    private val anyClass: IrClassSymbol,
    private val runtime: LuaRuntime,
    private val record: (IrDeclaration, LuaStatement) -> Unit,
) {
    class Method(spelling: String, val isStaticallyBound: Boolean = false) {
        val key = LuaStringLiteral(spelling.encodeToByteArray())
        val name = if (LuaName.isValid(spelling)) LuaName(spelling) else null
    }

    val equalsMethod = Method("equals")
    val objectMethod = LuaName("objectMethod")
    private val overriddenMethods = mutableSetOf<Method>()

    fun hasOverrides(method: Method): Boolean = method in overriddenMethods

    fun lookup(value: LuaName, method: Method, fallback: LuaName): LuaExpression =
        LuaBinaryOperation(LuaBinaryOperator.OR, LuaCall(objectMethod, listOf(value, method.key)), fallback)

    private val instanceKey by lazy { freshKey("_instance") }
    private val getObject = LuaName("getObject")
    private val classMT = LuaName("classMT")
    private val inherited = mutableListOf<LuaStatement>()
    val hashMethod = Method("hashCode")
    private val exports = LuaMemberExports(protocolKeys)
    private val reserved = protocolKeys.toMutableSet().apply { addAll(listOf("equals", "hashCode", "toString")) }
    private val stringMethod = Method("toString")
    private val metatableKey = LuaName("mtKey")
    private val constructorKey = LuaName("ctor")
    private val classes = mutableMapOf<IrClassSymbol, LuaName>()
    private val instanceMetatables = mutableMapOf<IrClassSymbol, LuaName>()
    private val testedClasses = mutableSetOf<IrClassSymbol>()
    // A superclass and subclass can be inner classes of different instances.
    private val outerFields = mutableMapOf<IrClass, LuaStringLiteral>()
    fun outerField(klass: IrClass): LuaStringLiteral = outerFields.getValue(klass)

    private val fields = mutableMapOf<IrFieldSymbol, LuaExpression>()
    private val delegateTokens = mutableMapOf<IrPropertySymbol, LuaIndex>()
    private val directAccessors = mutableMapOf<IrSimpleFunctionSymbol, LuaExpression>()
    private val dispatchSlots = mutableMapOf<IrSimpleFunctionSymbol, List<Method>>()
    private val internalMethods = mutableMapOf<IrClassSymbol, Map<Method, LuaIndex>>()
    private val functions = mutableMapOf<IrFunction, LuaIndex>()
    val declarations = mutableListOf<LuaStatement>()
    val localCount: Int get() = declarations.count { it is LuaLocalVariable || it is LuaLocalFunction }

    val symbols: Set<IrClassSymbol> get() = classes.keys
    fun instanceCheck(helper: LuaName, value: LuaName, target: IrClassSymbol): LuaCall {
        val classifier = classes[target] ?: unsupported("type check for ${target.owner.name}")
        testedClasses += target
        return LuaCall(helper, listOf(value, classifier, metatableKey))
    }

    fun exception(type: LuaExceptionClass, message: LuaExpression = LuaNilLiteral): LuaCall {
        val klass = classes.entries.singleOrNull { it.key.owner.classId == type.classId }?.value
            ?: unsupported("missing ${type.classId.asSingleFqName()}. Supply the Lua runtime KLIB with -libraries")
        return LuaCall(klass, listOf(message))
    }

    fun classValue(klass: IrClass): LuaName = classes.getValue(klass.symbol)

    private fun IrConstructor.isCallablePrimary(): Boolean =
        isPrimary && visibility == DescriptorVisibilities.PUBLIC && !hasAnnotation(luaIgnore)

    fun constructor(symbol: IrConstructorSymbol): LuaName? =
        if (symbol.owner.isCallablePrimary()) classes[symbol.owner.constructedClass.symbol] else null

    fun allocate(klass: IrClass): LuaCall {
        val mt = instanceMetatables[klass.symbol] ?: unsupported("allocation of ${klass.name}")
        return LuaCall(LuaBuiltIns.setmetatable, listOf(LuaEmptyTable, mt))
    }

    fun initializer(symbol: IrConstructorSymbol): LuaIndex =
        functions[symbol.owner] ?: unsupported("superclass constructor")

    fun staticFunction(symbol: IrSimpleFunctionSymbol): LuaIndex? =
        if (symbol.owner.dispatchReceiverParameter == null) symbol.owner.resolveFakeOverride()?.let { functions[it] } else null

    fun implementation(symbol: IrSimpleFunctionSymbol): LuaExpression {
        val target = symbol.owner.resolveFakeOverride()
        if (target != null && target.parent == anyClass.owner && target.isEquals()) return LuaBuiltIns.rawequal
        return target?.let { functions[it] } ?: unsupported("super call to ${symbol.owner.name}")
    }

    fun delegateToken(symbol: IrPropertySymbol): LuaIndex = delegateTokens[symbol] ?: unsupported("delegate metadata")

    fun field(symbol: IrFieldSymbol): LuaExpression = fields.getValue(symbol)
    fun directField(symbol: IrSimpleFunctionSymbol): LuaExpression? = directAccessors[symbol]

    fun interfaceMethodKey(owner: ClassId, name: Name): LuaExpression? = dispatchSlots.entries.firstOrNull { [symbol, _] ->
        symbol.owner.name == name && (symbol.owner.parent as? IrClass)?.classId == owner
    }?.value?.firstOrNull()?.key

    fun method(call: IrCall): Method? {
        dispatchSlots[call.symbol]?.firstOrNull()?.let { return it }
        if (call.dispatchReceiver?.type?.classOrNull !in classes) return null
        val function = call.symbol.owner
        return if (function.isEquals() && function.resolveFakeOverride()?.parent == anyClass.owner) equalsMethod else null
    }

    // Only the override of FunctionN.invoke or SuspendFunctionN.invoke supplies the hook. An unrelated
    // operator overload with the same Kotlin name remains an ordinary method.
    private fun IrSimpleFunction.implementsFunctionInvoke(): Boolean =
        name == OperatorNameConventions.INVOKE && overriddenSymbols.any {
            val receiver = it.owner.dispatchReceiverParameter?.type
            (receiver != null && (receiver.isFunction() || receiver.isSuspendFunction())) || it.owner.implementsFunctionInvoke()
        }

    fun registerCallableMetatable(mt: LuaName): LuaStatement = LuaIndexAssignment(LuaIndex(mt, metatableKey), mt)

    private fun declareSharedDispatch() {
        val self = LuaName("self")
        declarations += LuaLocalVariable(metatableKey, LuaEmptyTable)
        declarations += LuaLocalVariable(constructorKey, LuaEmptyTable)
        declarations += LuaLocalVariable(classMT, LuaEmptyTable)
        val klass = LuaName("class")
        val init = LuaName("init")
        val body = LuaBlock(
            listOf(
                LuaLocalVariable(self, LuaCall(LuaBuiltIns.setmetatable, listOf(LuaEmptyTable, LuaIndex(klass, metatableKey)))),
                LuaLocalVariable(init, LuaIndex(klass, constructorKey)),
                LuaCallStatement(LuaCall(init, listOf(self, LuaVararg))),
            ),
            LuaReturn(self),
        )
        declarations += LuaFunctionAssignment(classMT.member("__call"), listOf(klass), body, isVararg = true)
    }

    // Like K/JS, initialize all entries in declaration order on first use. The
    // holder uses the object guard independently of the enum instance constructor.
    val compareMethod by lazy { Method(freshKey("compareTo")) }
    private val enumText = LuaName("enumToString")
    private val enumGetOrdinal by lazy {
        val self = LuaName("self")
        val getter = LuaName("enumGetOrdinal")
        declarations += LuaLocalFunction(getter, listOf(self), LuaBlock(emptyList(), LuaReturn(LuaIndex(self, enumOrdinal))))
        getter
    }
    private val enumOrder = LuaName("enumCompareTo")
    private val enumHolders = mutableMapOf<IrClass, LuaName>()
    private val exportedEnums = mutableMapOf<IrClass, List<IrEnumEntry>>()
    private val entryIndices = mutableMapOf<IrEnumEntry, LuaIntegerLiteral>()
    val enumName by lazy { LuaStringLiteral(freshKey("name").encodeToByteArray()) }
    val enumOrdinal by lazy { LuaStringLiteral(freshKey("ordinal").encodeToByteArray()) }

    fun enumValues(klass: IrClass): LuaCall =
        LuaCall(getObject, listOf(enumHolders.getValue(klass), LuaStringLiteral(klass.name.asString().encodeToByteArray())))

    fun entryIndex(entry: IrEnumEntry): LuaIntegerLiteral = entryIndices.getValue(entry)

    fun generateEnums(translate: (IrClass, LuaName) -> LuaBlock): List<LuaStatement> =
        enumHolders.map { [klass, holder] ->
            val entries = LuaName("entries")
            val body = translate(klass, entries)
            val published = exportedEnums[klass]?.let { members ->
                val owner = classValue(klass)
                val publish = members.map { entry ->
                    LuaIndexAssignment(owner.member(entry.name.asString()), LuaIndex(entries, entryIndex(entry)))
                }
                val ready = LuaCallStatement(LuaCall(LuaBuiltIns.setmetatable, listOf(owner, LuaNilLiteral)))
                body.copy(statements = body.statements + publish + ready)
            } ?: body
            LuaFunctionAssignment(LuaIndex(holder, constructorKey), listOf(entries), published).also { record(klass, it) }
        }

    private fun declareEnum(klass: IrClass) {
        val holder = LuaName("entries${enumHolders.size}")
        enumHolders[klass] = holder
        declarations += LuaLocalVariable(holder, LuaEmptyTable)
        klass.declarations.filterIsInstance<IrEnumEntry>().forEachIndexed { index, entry ->
            entryIndices[entry] = LuaIntegerLiteral(index + 1L)
        }
        if (enumHolders.size == 1) {
            val self = LuaName("self")
            val other = LuaName("other")
            val difference = LuaBinaryOperation(LuaBinaryOperator.SUB, LuaIndex(self, enumOrdinal), LuaIndex(other, enumOrdinal))
            declarations += LuaLocalFunction(enumOrder, listOf(self, other), LuaBlock(emptyList(), LuaReturn(difference)))
            declarations += LuaLocalFunction(enumText, listOf(self), LuaBlock(emptyList(), LuaReturn(LuaIndex(self, enumName))))
        }
    }

    fun objectInstance(klass: IrClass): LuaIndex = classValue(klass).member(instanceKey)

    fun objectValue(symbol: IrClassSymbol): LuaCall =
        LuaCall(getObject, listOf(
            classes[symbol] ?: unsupported("object ${symbol.owner.name}"),
            LuaStringLiteral(symbol.owner.name.asString().encodeToByteArray()),
        ))

    // KL-039. Publish the allocation internally before calling the initializer so
    // recursive access reuses it. A failed initializer must never run again.
    private fun declareObjectAccessor(companions: List<IrClass>, initializers: LuaFileInitializers) {
        val klass = LuaName("class")
        val state = klass.member(instanceKey)
        val self = LuaName("self")
        val ok = LuaName("ok")
        val error = LuaName("err")
        val failed = LuaBooleanLiteral(false)
        val className = LuaName("className")
        // Native static calls may reach the companion before Kotlin has requested its owner.
        val companionGuards = companions.mapNotNull { companion ->
            val owner = companion.parent as IrClass
            val guard = if (owner.isEnumClass) enumValues(owner) else initializers.guard(owner) ?: return@mapNotNull null
            LuaIf(LuaBinaryOperation(LuaBinaryOperator.EQ, klass, classValue(companion)),
                LuaBlock(listOf(LuaCallStatement(guard))))
        }
        val body = companionGuards + listOf(
            LuaLocalVariable(self, state),
            LuaIf(self, LuaBlock(emptyList(), LuaReturn(self))),
            LuaIf(LuaBinaryOperation(LuaBinaryOperator.EQ, self, failed), LuaBlock(listOf(initializers.propagate(LuaNilLiteral, true, className)))),
            LuaAssignment(self, LuaCall(LuaBuiltIns.setmetatable, listOf(LuaEmptyTable, LuaIndex(klass, metatableKey)))),
            LuaIndexAssignment(state, self),
            LuaLocalVariable(ok, LuaNilLiteral),
            LuaLocalVariable(error, LuaNilLiteral),
            LuaMultipleAssignment(listOf(ok, error), LuaCall(LuaBuiltIns.pcall, listOf(LuaIndex(klass, constructorKey), self))),
            LuaIf(LuaUnaryOperation(LuaUnaryOperator.NOT, ok), LuaBlock(listOf(
                LuaIndexAssignment(state, failed),
                initializers.propagate(error, false, className),
            ))),
        ) + companions.map { companion ->
            // Only publish a fully initialized instance. Recursive reads above see the internal allocation.
            val owner = companion.parent as IrClass
            val target = classValue(owner)
            val normal = if (owner.hasCallableConstructor()) classMT else LuaNilLiteral
            LuaIf(LuaBinaryOperation(LuaBinaryOperator.EQ, klass, classValue(companion)), LuaBlock(listOf(
                LuaIndexAssignment(target.member(companion.companionKey()), self),
                LuaCallStatement(LuaCall(LuaBuiltIns.setmetatable, listOf(target, normal))),
            )))
        }
        declarations += LuaLocalFunction(getObject, listOf(klass, className), LuaBlock(body, LuaReturn(self)))
    }

    private fun IrClass.companionKey(): String = explicitLuaName() ?: name.asString()

    private fun IrClass.hasCallableConstructor(): Boolean =
        (kind == ClassKind.CLASS || isAnnotationClass) && modality != Modality.ABSTRACT && modality != Modality.SEALED &&
                primaryConstructor?.isCallablePrimary() == true

    fun declareAll(declarations: List<IrClass>, initializers: LuaFileInitializers) {
        val available = mutableSetOf<IrClass>()
        fun collect(klass: IrClass) {
            // Annotation metadata needs no class table. Nested ordinary classes still do.
            if (!klass.isAnnotationClass || klass.functions.any { it.isEquals() && !it.isFakeOverride }) available += klass
            klass.declarations.filterIsInstance<IrClass>().forEach(::collect)
            klass.declarations.filterIsInstance<IrEnumEntry>().forEach { it.correspondingClass?.let(::collect) }
        }
        declarations.forEach(::collect)
        if (available.isEmpty()) return
        declareSharedDispatch()
        // Protect stable keys before assigning any internal names, including those of dependencies.
        for (klass in available) exports.collect(klass, reserved)
        for (klass in available) {
            if (!klass.isEnumClass || !klass.isExported()) continue
            val entries = klass.declarations.filterIsInstance<IrEnumEntry>()
            for (entry in entries) {
                exports.reserveClassKey(klass, entry.name.asString())
                reserved += entry.name.asString()
            }
            exportedEnums[klass] = entries
        }
        val companions = available.filter { it.isCompanion && it.isExported() }
        for (companion in companions) {
            exports.reserveClassKey(companion.parent as IrClass, companion.companionKey())
            reserved += companion.companionKey()
        }
        fun visit(klass: IrClass) {
            if (klass.symbol in classes) return
            for (type in klass.superTypes) {
                if (type.isAny() || type.isFunction() || type.isSuspendFunction()) continue
                if (klass.isAnnotationClass && type.classOrNull?.owner?.classId == StandardClassIds.Annotation) continue
                if (klass.isEnumClass && type.classOrNull?.owner?.classId == StandardClassIds.Enum) continue
                val parent = type.classOrNull?.owner
                if (parent == null || parent !in available) unsupported("supertype of ${klass.name}")
                visit(parent)
            }
            declare(klass)
        }
        for (klass in available) {
            visit(klass)
            klass.declarations.filterIsInstance<IrSimpleFunction>().singleOrNull { it.origin == LUA_PROPERTY_INITIALIZER }?.let(initializers::register)
        }
        if (available.any { it.kind == ClassKind.OBJECT || it.isEnumClass }) declareObjectAccessor(companions, initializers)
        if (companions.isNotEmpty() || exportedEnums.isNotEmpty()) declareClassLookup(companions)
        for (companion in companions) {
            inherited += exports.staticForwarders(companion, classValue(companion.parent as IrClass), objectValue(companion.symbol))
        }
        if (hasOverrides(equalsMethod) || hasOverrides(stringMethod) || hasOverrides(compareMethod)) declareObjectMethod()
    }

    // KL-039. An unrelated lookup must not enter the companion initialization guard.
    private fun declareClassLookup(companions: List<IrClass>) {
        val klass = LuaName("class")
        val key = LuaName("key")
        val reads = companions.map { companion ->
            val name = companion.companionKey()
            val matches = LuaBinaryOperation(LuaBinaryOperator.EQ, key, LuaStringLiteral(name.encodeToByteArray()))
            val owner = LuaBinaryOperation(LuaBinaryOperator.EQ, klass, classValue(companion.parent as IrClass))
            val body = LuaBlock(emptyList(), LuaReturn(objectValue(companion.symbol)))
            LuaIf(LuaBinaryOperation(LuaBinaryOperator.AND, matches, owner), body)
        } + exportedEnums.flatMap { [owner, entries] ->
            val matches = LuaBinaryOperation(LuaBinaryOperator.EQ, klass, classValue(owner))
            entries.map { entry ->
                val name = LuaStringLiteral(entry.name.asString().encodeToByteArray())
                val requested = LuaBinaryOperation(LuaBinaryOperator.EQ, key, name)
                val values = LuaName("entries")
                val body = LuaBlock(listOf(LuaLocalVariable(values, enumValues(owner))), LuaReturn(LuaIndex(values, entryIndex(entry))))
                LuaIf(LuaBinaryOperation(LuaBinaryOperator.AND, matches, requested), body)
            }
        }
        val lookup = LuaName("lookup")
        val setup = mutableListOf<LuaStatement>(LuaLocalFunction(lookup, listOf(klass, key), LuaBlock(reads)))
        val owners = companions.mapTo(mutableSetOf()) { it.parent as IrClass } + exportedEnums.keys
        for ([callable, group] in owners.groupBy { it.hasCallableConstructor() }) {
            val mt = LuaName(if (callable) "lazyClassMT" else "lazyStaticMT")
            setup += LuaLocalVariable(mt, LuaEmptyTable)
            setup += LuaIndexAssignment(mt.member("__index"), lookup)
            if (callable) setup += LuaIndexAssignment(mt.member("__call"), classMT.member("__call"))
            for (owner in group) {
                setup += LuaCallStatement(LuaCall(LuaBuiltIns.setmetatable, listOf(classValue(owner), mt)))
            }
        }
        declarations += LuaDo(LuaBlock(setup))
    }

    // Read the dispatch slot from the protected Kotlin class. Never invoke a
    // foreign table's __index just because it reached Kotlin through Any.
    private fun declareObjectMethod() {
        val value = LuaName("value")
        val key = LuaName("key")
        val klass = LuaName("class")
        val mt = LuaName("mt")
        fun table(name: LuaName) = LuaBinaryOperation(
            LuaBinaryOperator.EQ, LuaCall(LuaBuiltIns.type, listOf(name)), LuaStringLiteral("table".encodeToByteArray())
        )
        val lookup = LuaBinaryOperation(LuaBinaryOperator.AND, table(klass), LuaCall(LuaBuiltIns.rawget, listOf(klass, metatableKey)))
        val body = LuaBlock(listOf(
            LuaLocalVariable(klass, LuaBinaryOperation(LuaBinaryOperator.AND, table(value), LuaCall(LuaBuiltIns.getmetatable, listOf(value)))),
            LuaLocalVariable(mt, lookup),
        ), LuaReturn(LuaBinaryOperation(LuaBinaryOperator.AND, mt, LuaIndex(mt, key))))
        declarations += LuaLocalFunction(objectMethod, listOf(value, key), body)
    }

    // Instance fields and methods share Lua lookup. Allocate fresh keys across the link so a
    // subclass cannot shadow inherited storage. Source spellings are hints, even for public members.
    private fun freshKey(hint: String): String {
        var candidate = hint
        var suffix = 0
        while (!reserved.add(candidate)) candidate = "${hint}_${suffix++}"
        return candidate
    }

    // Any is a built-in without an emitted initializer. Its instances still use
    // the same protected metatable and identity methods as ordinary objects.
    private val anyTables by lazy {
        if (classes.isEmpty()) declareSharedDispatch()
        val descriptor = LuaName("anyClass")
        descriptor to declareTables(descriptor, concrete = true, callable = false)
    }

    val anyDescriptor: LuaName get() = anyTables.first

    fun newAny(): LuaCall = LuaCall(LuaBuiltIns.setmetatable, listOf(LuaEmptyTable, anyTables.second))

    private fun declareTables(name: LuaName, concrete: Boolean, callable: Boolean): LuaName {
        val mt = LuaName("${name.identifier}MT")
        val classValue = if (callable) {
            LuaCall(LuaBuiltIns.setmetatable, listOf(LuaEmptyTable, classMT))
        } else LuaEmptyTable
        declarations += LuaLocalVariable(name, classValue)
        declarations += LuaLocalVariable(mt, LuaEmptyTable)
        if (concrete) {
            declarations += LuaIndexAssignment(LuaIndex(name, metatableKey), mt)
        }
        declarations += LuaIndexAssignment(mt.member("__index"), mt)
        declarations += LuaIndexAssignment(mt.member("__metatable"), name)

        declarations += LuaIndexAssignment(LuaIndex(mt, equalsMethod.key), LuaBuiltIns.rawequal)
        declarations += LuaIndexAssignment(LuaIndex(mt, hashMethod.key), runtime.identityHashCode)
        declarations += LuaIndexAssignment(LuaIndex(mt, stringMethod.key), runtime.objectToString)
        declarations += LuaIndexAssignment(mt.member("__tostring"), runtime.objectToString)
        declarations += LuaIndexAssignment(mt.member("__eq"), runtime.equalsDispatcher)
        return mt
    }

    private fun declare(klass: IrClass) {
        if (klass.isExternal) unsupported("class ${klass.name}")
        if (klass.isInner) outerFields[klass] = LuaStringLiteral(freshKey("_outer").encodeToByteArray())
        val concrete = klass.kind != ClassKind.INTERFACE && klass.modality != Modality.ABSTRACT && klass.modality != Modality.SEALED
        val name = LuaName("c${classes.size}")
        classes[klass.symbol] = name
        val mt = declareTables(name, concrete, klass.hasCallableConstructor())
        if (concrete) instanceMetatables[klass.symbol] = mt

        if (klass.isEnumClass) declareEnum(klass)
        if (klass.isEnumClass || klass.isEnumEntry) {
            val owner = if (klass.isEnumClass) klass else klass.superTypes.first().classOrNull?.owner
            if (owner != null && owner in exportedEnums) bindOrdering(owner, compareMethod, mt)
            declarations += LuaIndexAssignment(LuaIndex(mt, compareMethod.key), enumOrder)
            declarations += LuaIndexAssignment(LuaIndex(mt, stringMethod.key), enumText)
            declarations += LuaIndexAssignment(mt.member("__tostring"), runtime.toStringDispatcher)
        }

        // An internal virtual member may have no fake override outside its declaring KLIB.
        // Keep its dispatch slot even when a subclass declares an unrelated member with the same name.
        val pending = klass.superTypes.firstNotNullOfOrNull { internalMethods[it.classOrNull] }.orEmpty().toMutableMap()
        val declaredInternal = mutableMapOf<Method, LuaIndex>()
        val scope = exports.Scope(klass)
        fun method(function: IrSimpleFunction, hint: String) {
            // Keep all inherited dispatch operations, including those joined by a fake override.
            val overridden = function.overriddenSymbols.flatMap { dispatchSlots[it].orEmpty() }.distinct()
            val target = function.resolveFakeOverride() ?: function.resolveFakeOverrideMaybeAbstract() ?: return
            // KT-86953: a deserialized companion member may acquire an instance
            // fake override. Its static implementation has no virtual dispatch slot.
            if (target.isStaticMethodOfClass) return
            if ((target.parent as? IrClass)?.classId == StandardClassIds.Comparable && target.name == OperatorNameConventions.COMPARE_TO) {
                dispatchSlots[function.symbol] = listOf(compareMethod)
                overriddenMethods += compareMethod
                return
            }
            if ((target.parent as? IrClass)?.classId == StandardClassIds.Enum) {
                when {
                    target.name == OperatorNameConventions.COMPARE_TO -> dispatchSlots[function.symbol] = listOf(compareMethod)
                    target.isEquals() -> dispatchSlots[function.symbol] = listOf(equalsMethod)
                    target.isHashCode() -> dispatchSlots[function.symbol] = listOf(hashMethod)
                    target.isToString() -> dispatchSlots[function.symbol] = listOf(stringMethod)
                    else -> {
                        val field = when (target.correspondingPropertySymbol?.owner?.name?.asString()) {
                            "name" -> enumName
                            "ordinal" -> enumOrdinal
                            else -> return
                        }
                        directAccessors[function.symbol] = field
                        // Enum properties use direct storage, but an interface receiver calls its getter.
                        dispatchSlots[function.symbol] = overridden
                        for (slot in overridden) {
                            inherited += LuaIndexAssignment(LuaIndex(mt, slot.key), if (field == enumName) enumText else enumGetOrdinal)
                        }
                    }
                }
                return
            }
            if (target.parent == anyClass.owner) return
            val anyMethod = when {
                target.isEquals() -> equalsMethod
                target.isHashCode() -> hashMethod
                target.isToString() -> stringMethod
                else -> null
            }
            if (anyMethod != null) overriddenMethods += anyMethod
            else scope.method(function)
            // Inlining substitutes reified type arguments. There is no runtime implementation to dispatch.
            if (function.isInline && function.typeParameters.any { it.isReified }) return

            val field = directAccessors[target.symbol]
            if (field != null) {
                directAccessors[function.symbol] = field
                if (overridden.isEmpty()) return
            }

            val slots = overridden.ifEmpty {
                // A subclass in another KLIB has no fake override for a final internal helper.
                val direct = function.visibility == DescriptorVisibilities.PRIVATE ||
                        (function.visibility == DescriptorVisibilities.INTERNAL && function.modality == Modality.FINAL)
                listOf(anyMethod ?: Method(freshKey(if (scope.exported) "_$hint" else hint), direct))
            }
            dispatchSlots[function.symbol] = slots
            for (slot in slots) pending.remove(slot)
            if (target.modality == Modality.ABSTRACT) return

            // A final field can acquire an interface obligation in a subclass. Emit its original
            // IR accessor once as a bridge, retaining direct access for concrete receivers.
            val body = functions.getOrPut(target) { LuaIndex(mt, slots.first().key) }
            exports.bind(function, mt, body)
            scope.arithmeticHook(function)?.let { hook ->
                inherited += arithmeticBridge(klass, mt.member(hook), body, hook == "__unm")
            }
            scope.orderingContract(function)?.let { contract ->
                bindOrdering(contract.parent as IrClass, dispatchSlots.getValue(contract.symbol).first(), mt)
            }
            if (function.implementsFunctionInvoke()) {
                // Lua calls the real metatable. getmetatable exposes the protected class
                // table instead, so publish the same function there for KL-014 checks.
                inherited += LuaIndexAssignment(mt.member("__call"), body)
                inherited += LuaIndexAssignment(name.member("__call"), body)
            }
            if (target.isToString()) {
                inherited += LuaIndexAssignment(mt.member("__tostring"), runtime.toStringDispatcher)
            }
            for (slot in slots) {
                if (function.visibility == DescriptorVisibilities.INTERNAL && !slot.isStaticallyBound) {
                    declaredInternal[slot] = body
                }
                val destination = LuaIndex(mt, slot.key)
                if (destination != body) inherited += LuaIndexAssignment(destination, body)
            }
        }

        for (member in klass.declarations) {
            if (member.origin == IrDeclarationOrigin.ENUM_CLASS_SPECIAL_MEMBER || member.origin == LUA_PROPERTY_INITIALIZER) continue
            when (member) {
                is IrField -> fields[member.symbol] = LuaStringLiteral(freshKey(member.name.asString()).encodeToByteArray())
                is IrEnumEntry -> Unit // Initialized by the shared enum guard.
                is IrClass -> Unit // Collected separately.
                is IrConstructor -> {
                    // Delegation calls these initializers on the already allocated receiver.
                    functions[member] = if (member.isPrimary) LuaIndex(name, constructorKey) else name.member(freshKey("_init"))
                }
                is IrSimpleFunction -> {
                    if (member.dispatchReceiverParameter == null) {
                        if (member.isFakeOverride) continue
                        // LocalDeclarationsLowering lifts local functions into the nearest class or file.
                        functions[member] = name.member(freshKey(member.name.asString()))
                    } else {
                        method(member, member.name.asString())
                    }
                }
                is IrAnonymousInitializer -> Unit // Emitted at the instance initializer call.
                is IrProperty -> {
                    val property = member.name.asString()
                    if (member.isDelegated && !member.isFakeOverride) {
                        // One token per declaration, shared by provideDelegate and both accessors.
                        val token = name.member(freshKey("_property_$property"))
                        delegateTokens[member.symbol] = token
                        declarations += LuaIndexAssignment(token, runtime.delegateToken(property))
                    }
                    if (member.getter?.isStaticMethodOfClass == true) {
                        if (member.isFakeOverride) continue
                        member.backingField?.let { fields[it.symbol] = LuaStringLiteral(freshKey(property).encodeToByteArray()) }
                        member.getter?.let { functions[it] = name.member(freshKey("get_$property")) }
                        member.setter?.let { functions[it] = name.member(freshKey("set_$property")) }
                        continue
                    }
                    val field = member.backingField
                    val exportedKey = scope.field(member)
                    if (member.usesFieldStorage && field != null) {
                        // Reads through Enum<*> must use the same slots as concrete enum constants.
                        val key = when {
                            klass.classId == StandardClassIds.Enum && property == "name" -> enumName
                            klass.classId == StandardClassIds.Enum && property == "ordinal" -> enumOrdinal
                            else -> {
                                val storage = exportedKey ?: freshKey(if (scope.exported) "_$property" else property)
                                LuaStringLiteral(storage.encodeToByteArray())
                            }
                        }
                        fields[field.symbol] = key
                        member.getter?.let { directAccessors[it.symbol] = key }
                        member.setter?.let { directAccessors[it.symbol] = key }
                    } else {
                        if (field != null) fields[field.symbol] = LuaStringLiteral(freshKey("_${klass.name}_$property").encodeToByteArray())
                        // Use familiar accessor spellings as hints for new dispatch slots.
                        val [read, write] = member.luaAccessorNames()
                        member.getter?.let { method(it, read) }
                        member.setter?.let { method(it, write) }
                    }
                }
                else -> unsupported("member of ${klass.name}")
            }
        }
        for ([slot, body] in pending) {
            inherited += LuaIndexAssignment(LuaIndex(mt, slot.key), body)
        }
        if (declaredInternal.isNotEmpty() || pending.isNotEmpty()) internalMethods[klass.symbol] = declaredInternal + pending
    }

    // Lua 5.1 compares handler identities. Share each pair across the override chain,
    // looking up the Kotlin dispatch slot on the actual left receiver.
    private val orderingTables = mutableMapOf<Pair<IrClass, Method>, LuaName>()

    private fun bindOrdering(owner: IrClass, slot: Method, mt: LuaName) {
        val shared = orderingTables.getOrPut(owner to slot) { mt }
        val self = LuaName("self")
        val other = LuaName("other")
        val method = LuaName("method")
        val args = listOf(self, other)
        val key = slot.key
        for ([name, operation] in listOf("__lt" to LuaBinaryOperator.LT, "__le" to LuaBinaryOperator.LE)) {
            if (shared != mt) {
                inherited += LuaIndexAssignment(mt.member(name), shared.member(name))
                continue
            }
            val valid = LuaBinaryOperation(LuaBinaryOperator.AND,
                instanceCheck(runtime.isInstance, self, owner.symbol),
                instanceCheck(runtime.isInstance, other, owner.symbol),
            )
            val error = LuaCallStatement(LuaCall(LuaBuiltIns.error, listOf(LuaStringLiteral("Invalid comparison operands".encodeToByteArray()))))
            val result = LuaBinaryOperation(operation, LuaCall(method, args), LuaIntegerLiteral(0))
            inherited += LuaFunctionAssignment(mt.member(name), args, LuaBlock(listOf(
                LuaIf(LuaUnaryOperation(LuaUnaryOperator.NOT, valid), LuaBlock(listOf(error))),
                LuaLocalVariable(method, LuaIndex(self, key)),
            ), LuaReturn(result)))
        }
    }

    // KL-045. Lua can select the right operand's hook without swapping operands.
    private fun arithmeticBridge(klass: IrClass, slot: LuaIndex, body: LuaIndex, unary: Boolean): LuaStatement {
        val self = LuaName("self")
        val args = if (unary) listOf(self) else listOf(self, LuaName("other"))
        val method = LuaName("method")
        val invalid = LuaUnaryOperation(LuaUnaryOperator.NOT, instanceCheck(runtime.isInstance, self, klass.symbol))
        val error = LuaCallStatement(LuaCall(LuaBuiltIns.error, listOf(LuaStringLiteral("Invalid operator receiver".encodeToByteArray()))))
        return LuaFunctionAssignment(slot, args, LuaBlock(listOf(
            LuaIf(invalid, LuaBlock(listOf(error))),
            LuaLocalVariable(method, body),
        ), LuaReturn(LuaCall(method, args))))
    }

    // Runtime helpers are local functions, so install their references after
    // function emission alongside the other shared method implementations.
    fun bindEquals(klass: IrClassSymbol, implementation: LuaName) {
        val mt = instanceMetatables.getValue(klass)
        inherited += LuaIndexAssignment(LuaIndex(mt, equalsMethod.key), implementation)
    }

    fun bindNativeString(klass: IrClassSymbol, bytes: LuaName) {
        inherited += LuaIndexAssignment(instanceMetatables.getValue(klass).member("__tostring"), bytes)
    }

    fun generate(
        translate: (IrFunction) -> Pair<List<LuaName>, LuaBlock>,
        defaultProvider: (IrValueParameter) -> LuaName,
    ): List<LuaStatement> =
        functions.map { [function, target] ->
            val [parameters, body] = translate(function)
            val init = LuaName("init")
            val exported = function is IrConstructor &&
                    (function in exports.factories || function.isCallablePrimary() && function.constructedClass.isExported())
            val adapter = if (exported) {
                // The class dispatcher or named factory allocates self. It is not a Kotlin constructor parameter.
                exportAdapter(function, init, defaultProvider, listOf(parameters.first()))
            } else null
            val definition = if (adapter == null) {
                LuaFunctionAssignment(target, parameters, body)
            } else {
                LuaDo(LuaBlock(listOf(
                    LuaLocalFunction(init, parameters, body),
                    LuaFunctionAssignment(target, adapter.parameters, adapter.body, isVararg = true),
                )))
            }
            definition.also { record(function, it) }
        } + exports.factories.map { [constructor, name] ->
            val owner = constructor.constructedClass
            val init = LuaName("init")
            val self = LuaName("self")
            val body = LuaBlock(listOf(
                LuaLocalVariable(self, allocate(owner)),
                LuaLocalVariable(init, initializer(constructor.symbol)),
                LuaCallStatement(LuaCall(init, listOf(self, LuaVararg))),
            ), LuaReturn(self))
            LuaFunctionAssignment(classValue(owner).member(name), emptyList(), body, isVararg = true)
        } + inherited + exports.generate(defaultProvider) + typeMarkers()

    // All bodies have now been translated. Retain only membership queried by this link.
    private fun typeMarkers(): List<LuaStatement> = buildList {
        for (target in testedClasses) {
            for ([klass, mt] in instanceMetatables) {
                if (klass.owner.isSubclassOf(target.owner)) {
                    add(LuaIndexAssignment(LuaIndex(mt, classes.getValue(target)), LuaBooleanLiteral(true)))
                }
            }
        }
    }

    private companion object {
        val protocolKeys = setOf(
            "__index", "__newindex", "__metatable", "__call", "__eq", "__lt", "__le", "__len", "__concat",
            "__add", "__sub", "__mul", "__div", "__idiv", "__mod", "__pow", "__unm", "__tostring", "__iter", "__mode", "__gc",
            "__band", "__bor", "__bxor", "__bnot", "__shl", "__shr", "__pairs", "__name", "__close",
        )
    }
}
