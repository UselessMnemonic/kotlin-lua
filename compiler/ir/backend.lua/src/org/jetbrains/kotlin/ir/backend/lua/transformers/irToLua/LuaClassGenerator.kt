/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.transformers.irToLua

import org.jetbrains.kotlin.descriptors.ClassKind
import org.jetbrains.kotlin.descriptors.DescriptorVisibilities
import org.jetbrains.kotlin.descriptors.Modality
import org.jetbrains.kotlin.ir.backend.lua.runtime.LuaBuiltIns
import org.jetbrains.kotlin.ir.declarations.*
import org.jetbrains.kotlin.ir.expressions.IrCall
import org.jetbrains.kotlin.ir.symbols.*
import org.jetbrains.kotlin.ir.types.classOrNull
import org.jetbrains.kotlin.ir.types.isAny
import org.jetbrains.kotlin.ir.util.constructedClass
import org.jetbrains.kotlin.ir.util.isEquals
import org.jetbrains.kotlin.ir.util.isSimpleProperty
import org.jetbrains.kotlin.ir.util.resolveFakeOverride
import org.jetbrains.kotlin.ir.util.resolveFakeOverrideMaybeAbstract
import org.jetbrains.kotlin.lua.ast.*
import org.jetbrains.kotlin.util.capitalizeDecapitalize.capitalizeAsciiOnly

private fun LuaName.member(name: String): LuaIndex = LuaIndex(this, LuaStringLiteral(name.encodeToByteArray()))

/** Allocate class identities before emitting any bodies, including mutually recursive references. */
@OptIn(UnsafeDuringIrConstructionAPI::class)
internal class LuaClassGenerator(private val anyClass: IrClassSymbol) {
    class Method(val spelling: String, val isPrivate: Boolean = false) {
        val key = LuaStringLiteral(spelling.encodeToByteArray())
        val name = if (LuaName.isValid(spelling)) LuaName(spelling) else null
    }

    private val equalsDispatcher = LuaName("equalsDispatcher")
    private val equalsMethod = Method("equals")
    private val classMT = LuaName("classMT")
    private val inherited = mutableListOf<LuaStatement>()
    private val reserved = mutableSetOf<String>()
    private val metatableKey = LuaName("mtKey")
    private val constructorKey = LuaName("ctor")
    private val classes = mutableMapOf<IrClassSymbol, LuaName>()
    private val fields = mutableMapOf<IrFieldSymbol, LuaExpression>()
    private val directAccessors = mutableMapOf<IrSimpleFunctionSymbol, LuaExpression>()
    private val methods = mutableMapOf<IrSimpleFunctionSymbol, Method>()
    private val functions = mutableMapOf<IrFunction, LuaIndex>()
    val declarations = mutableListOf<LuaStatement>()
    val localCount: Int get() = declarations.count { it is LuaLocalVariable || it is LuaLocalFunction }

    val symbols: Set<IrClassSymbol> get() = classes.keys
    fun constructor(symbol: IrConstructorSymbol): LuaName? = classes[symbol.owner.constructedClass.symbol]
    fun initializer(symbol: IrConstructorSymbol): LuaIndex =
        functions[symbol.owner] ?: unsupported("superclass constructor")

    fun implementation(symbol: IrSimpleFunctionSymbol): LuaIndex =
        symbol.owner.resolveFakeOverride()?.let { functions[it] } ?: unsupported("super call to ${symbol.owner.name}")

    fun field(symbol: IrFieldSymbol): LuaExpression = fields.getValue(symbol)
    fun directField(symbol: IrSimpleFunctionSymbol): LuaExpression? = directAccessors[symbol]

    fun method(call: IrCall): Method? {
        methods[call.symbol]?.let { return it }
        if (call.dispatchReceiver?.type?.classOrNull !in classes) return null
        val function = call.symbol.owner
        return if (function.isEquals() && function.resolveFakeOverride()?.parent == anyClass.owner) equalsMethod else null
    }

    private fun declareSharedDispatch() {
        // Lua 5.1 compares __eq by function identity. Dispatch through the receiver's equals slot.
        val self = LuaName("self")
        val other = LuaName("other")
        val dispatch = LuaCall(self, listOf(other), equalsMethod.name)
        declarations += LuaLocalFunction(equalsDispatcher, listOf(self, other), LuaBlock(emptyList(), LuaReturn(dispatch)))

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

    fun declareAll(declarations: List<IrClass>) {
        if (declarations.isEmpty()) return
        declareSharedDispatch()
        // Reserve public spellings across the link before assigning backing keys. A subclass
        // may introduce a member whose name would otherwise shadow a base class's storage.
        for (klass in declarations) {
            for (member in klass.declarations) if (member is IrDeclarationWithName) reserved += member.name.asString()
        }
        val available = declarations.toSet()
        fun visit(klass: IrClass) {
            if (klass.symbol in classes) return
            for (type in klass.superTypes) {
                if (type.isAny()) continue
                val parent = type.classOrNull?.owner
                if (parent == null || parent !in available) unsupported("supertype of ${klass.name}")
                visit(parent)
            }
            declare(klass)
        }
        declarations.forEach(::visit)
    }

    private fun declare(klass: IrClass) {
        if ((klass.kind != ClassKind.CLASS && klass.kind != ClassKind.INTERFACE) || klass.isExternal ||
            klass.isValue || klass.isData || klass.typeParameters.isNotEmpty() || klass.modality == Modality.SEALED
        ) unsupported("class ${klass.name}")
        val concrete = klass.kind == ClassKind.CLASS && klass.modality != Modality.ABSTRACT
        val name = LuaName("c${classes.size}")
        val mt = LuaName("${name.identifier}MT")
        classes[klass.symbol] = name
        val classValue = if (concrete) LuaCall(LuaBuiltIns.setmetatable, listOf(LuaEmptyTable, classMT)) else LuaEmptyTable
        declarations += LuaLocalVariable(name, classValue)
        declarations += LuaLocalVariable(mt, LuaEmptyTable)
        if (concrete) declarations += LuaIndexAssignment(LuaIndex(name, metatableKey), mt)
        declarations += LuaIndexAssignment(mt.member("__index"), mt)
        declarations += LuaIndexAssignment(mt.member("__metatable"), name)

        declarations += LuaIndexAssignment(LuaIndex(mt, equalsMethod.key), LuaBuiltIns.rawequal)
        declarations += LuaIndexAssignment(mt.member("__eq"), equalsDispatcher)

        // As in Kotlin/JS NameTable, reserve stable spellings before assigning fresh names.
        // The underscore prefix also keeps these separate from generated get/set/is accessors.
        val used = mutableSetOf("equals")
        fun memberName(member: IrDeclarationWithVisibility, spelling: String): String {
            if (member is IrField || member.visibility != DescriptorVisibilities.PUBLIC) {
                val base = "_${klass.name.asString()}_$spelling"
                var candidate = base
                var suffix = 0
                while (!reserved.add(candidate)) candidate = "${base}_${suffix++}"
                return candidate
            }
            if (spelling in protocolKeys || !used.add(spelling)) unsupported("conflicting member ${klass.name}.$spelling")
            return spelling
        }

        fun method(function: IrSimpleFunction, spelling: String) {
            val overridden = function.overriddenSymbols.mapNotNull { methods[it] }.distinctBy { it.spelling }
            if (overridden.size > 1) unsupported("incompatible inherited names for ${function.name}")
            val method = overridden.singleOrNull()?.also {
                if (!used.add(it.spelling)) unsupported("conflicting member ${klass.name}.${it.spelling}")
            } ?: Method(memberName(function, spelling), function.visibility == DescriptorVisibilities.PRIVATE)
            methods[function.symbol] = method
            if (function.modality != Modality.ABSTRACT) functions[function] = LuaIndex(mt, method.key)
        }

        // Kotlin IR has already selected the effective implementation, including interface defaults.
        // Copy the shared function reference only after all bodies have been installed.
        fun inherit(function: IrSimpleFunction) {
            val target = function.resolveFakeOverride() ?: function.resolveFakeOverrideMaybeAbstract() ?: return
            if (target.parent == anyClass.owner) return
            directAccessors[target.symbol]?.let {
                directAccessors[function.symbol] = it
                return
            }
            val method = methods[target.symbol] ?: unsupported("inherited method ${function.name}")
            if (!used.add(method.spelling)) unsupported("conflicting member ${klass.name}.${method.spelling}")
            methods[function.symbol] = method
            if (target.modality != Modality.ABSTRACT) {
                inherited += LuaIndexAssignment(LuaIndex(mt, method.key), implementation(target.symbol))
            }
        }

        for (member in klass.declarations) {
            when (member) {
                is IrConstructor -> {
                    if (!member.isPrimary) unsupported("secondary constructor")
                    if (concrete && member.visibility != DescriptorVisibilities.PUBLIC) unsupported("non-public constructor")
                    functions[member] = LuaIndex(name, constructorKey)
                }
                is IrSimpleFunction -> if (member.isFakeOverride) inherit(member) else method(member, member.name.asString())
                is IrAnonymousInitializer -> Unit // Emitted at the instance initializer call.
                is IrProperty -> {
                    if (member.isFakeOverride) {
                        val target = member.resolveFakeOverride()
                        if (target?.getter?.symbol in directAccessors && target?.visibility == DescriptorVisibilities.PUBLIC &&
                            !used.add(member.name.asString())
                        ) unsupported("conflicting member ${klass.name}.${member.name}")
                        member.getter?.let(::inherit)
                        member.setter?.let(::inherit)
                        continue
                    }
                    if (member.isDelegated || member.isLateinit) unsupported("property ${member.name}")
                    val property = member.name.asString()
                    val field = member.backingField
                    if (member.isSimpleProperty && field != null && member.overriddenSymbols.isEmpty()) {
                        val key = LuaStringLiteral(memberName(member, property).encodeToByteArray())
                        fields[field.symbol] = key
                        member.getter?.let { directAccessors[it.symbol] = key }
                        member.setter?.let { directAccessors[it.symbol] = key }
                    } else {
                        if (field != null) fields[field.symbol] = LuaStringLiteral(memberName(field, property).encodeToByteArray())
                        // JVM-style accessor names (KL-018), including Boolean-style isX names.
                        val isPrefixed = property.startsWith("is") && property.length > 2 && property[2] !in 'a'..'z'
                        val suffix = if (isPrefixed) property.drop(2) else property.capitalizeAsciiOnly()
                        member.getter?.let { method(it, if (isPrefixed) property else "get$suffix") }
                        member.setter?.let { method(it, "set$suffix") }
                    }
                }
                else -> unsupported("member of ${klass.name}")
            }
        }
    }

    fun generate(translate: (IrFunction) -> Pair<List<LuaName>, LuaBlock>): List<LuaStatement> =
        functions.map { [function, target] ->
            val [parameters, body] = translate(function)
            LuaFunctionAssignment(target, parameters, body)
        } + inherited

    private companion object {
        val protocolKeys = setOf(
            "__index", "__newindex", "__metatable", "__call", "__eq", "__lt", "__le", "__len", "__concat",
            "__add", "__sub", "__mul", "__div", "__idiv", "__mod", "__pow", "__unm", "__tostring", "__iter", "__mode", "__gc",
            "__band", "__bor", "__bxor", "__bnot", "__shl", "__shr", "__pairs", "__name", "__close",
        )
    }
}
