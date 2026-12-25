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
import org.jetbrains.kotlin.ir.symbols.*
import org.jetbrains.kotlin.ir.expressions.IrCall
import org.jetbrains.kotlin.ir.types.classOrNull
import org.jetbrains.kotlin.ir.types.isAny
import org.jetbrains.kotlin.ir.util.constructedClass
import org.jetbrains.kotlin.ir.util.isEquals
import org.jetbrains.kotlin.ir.util.isSimpleProperty
import org.jetbrains.kotlin.ir.util.resolveFakeOverride
import org.jetbrains.kotlin.lua.ast.*
import org.jetbrains.kotlin.util.capitalizeDecapitalize.capitalizeAsciiOnly

private fun LuaName.member(name: String): LuaIndex = LuaIndex(this, LuaStringLiteral(name.encodeToByteArray()))

/** Allocate class identities before emitting any bodies, including mutually recursive references. */
@OptIn(UnsafeDuringIrConstructionAPI::class)
internal class LuaClassGenerator(private val anyClass: IrClassSymbol) {
    private class Tables(val name: LuaName, val metatable: LuaName)
    class Method(val key: LuaExpression, val name: LuaName?)

    private val equalsDispatcher = LuaName("equalsDispatcher")
    private val equalsMethod = Method(LuaStringLiteral("equals".encodeToByteArray()), LuaName("equals"))
    private val classMT = LuaName("classMT")
    private val constructorKey = LuaName("ctor")
    private val classes = mutableMapOf<IrClassSymbol, Tables>()
    private val fields = mutableMapOf<IrFieldSymbol, LuaExpression>()
    private val directAccessors = mutableMapOf<IrSimpleFunctionSymbol, LuaExpression>()
    private val methods = mutableMapOf<IrSimpleFunctionSymbol, Method>()
    private val functions = mutableMapOf<IrFunction, LuaIndex>()
    val declarations = mutableListOf<LuaStatement>()
    val localCount: Int get() = declarations.count { it is LuaLocalVariable || it is LuaLocalFunction }

    val symbols: Set<IrClassSymbol> get() = classes.keys
    fun constructor(symbol: IrConstructorSymbol): LuaName? = classes[symbol.owner.constructedClass.symbol]?.name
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

        declarations += LuaLocalVariable(constructorKey, LuaEmptyTable)
        declarations += LuaLocalVariable(classMT, LuaEmptyTable)
        val klass = LuaName("class")
        val init = LuaName("init")
        val body = LuaBlock(
            listOf(LuaLocalVariable(init, LuaIndex(klass, constructorKey))),
            LuaReturn(LuaCall(init, listOf(LuaVararg))),
        )
        declarations += LuaFunctionAssignment(classMT.member("__call"), listOf(klass), body, isVararg = true)
    }

    fun declare(klass: IrClass) {
        if (klass.kind != ClassKind.CLASS || klass.modality != Modality.FINAL || klass.isValue || klass.isData ||
            klass.typeParameters.isNotEmpty() || klass.superTypes.any { !it.isAny() }
        ) unsupported("class ${klass.name}")
        if (classes.isEmpty()) declareSharedDispatch()
        val name = LuaName("c${classes.size}")
        val mt = LuaName("${name.identifier}MT")
        classes[klass.symbol] = Tables(name, mt)
        declarations += LuaLocalVariable(name, LuaCall(LuaBuiltIns.setmetatable, listOf(LuaEmptyTable, classMT)))
        declarations += LuaLocalVariable(mt, LuaEmptyTable)
        declarations += LuaIndexAssignment(mt.member("__index"), mt)
        declarations += LuaIndexAssignment(mt.member("__metatable"), name)

        declarations += LuaIndexAssignment(LuaIndex(mt, equalsMethod.key), LuaBuiltIns.rawequal)
        declarations += LuaIndexAssignment(mt.member("__eq"), equalsDispatcher)

        // As in Kotlin/JS NameTable, reserve stable spellings before assigning fresh names.
        // The underscore prefix also keeps these separate from generated get/set/is accessors.
        val reserved = klass.declarations.filterIsInstance<IrDeclarationWithName>().mapTo(mutableSetOf()) { it.name.asString() }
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
            if (function.overriddenSymbols.isNotEmpty()) unsupported("override of ${function.name}")
            val identifier = memberName(function, spelling)
            val key = LuaStringLiteral(identifier.encodeToByteArray())
            methods[function.symbol] = Method(key, if (LuaName.isValid(identifier)) LuaName(identifier) else null)
            functions[function] = LuaIndex(mt, key)
        }

        for (member in klass.declarations) {
            when (member) {
                is IrConstructor -> {
                    if (!member.isPrimary) unsupported("secondary constructor")
                    if (member.visibility != DescriptorVisibilities.PUBLIC) unsupported("non-public constructor")
                    functions[member] = LuaIndex(name, constructorKey)
                }
                is IrSimpleFunction -> if (!member.isFakeOverride) method(member, member.name.asString())
                is IrAnonymousInitializer -> Unit // Emitted at the instance initializer call.
                is IrProperty -> {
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

    fun generate(translate: (IrFunction, LuaName?) -> Pair<List<LuaName>, LuaBlock>): List<LuaStatement> =
        functions.map { [function, target] ->
            val mt = if (function is IrConstructor) classes.getValue(function.constructedClass.symbol).metatable else null
            val [parameters, body] = translate(function, mt)
            LuaFunctionAssignment(target, parameters, body)
        }

    private companion object {
        val protocolKeys = setOf(
            "__index", "__newindex", "__metatable", "__call", "__eq", "__lt", "__le", "__len", "__concat",
            "__add", "__sub", "__mul", "__div", "__idiv", "__mod", "__pow", "__unm", "__tostring", "__iter", "__mode", "__gc",
            "__band", "__bor", "__bxor", "__bnot", "__shl", "__shr", "__pairs", "__name", "__close",
        )
    }
}
