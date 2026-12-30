/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.transformers.irToLua

import org.jetbrains.kotlin.descriptors.DescriptorVisibilities
import org.jetbrains.kotlin.descriptors.Modality
import org.jetbrains.kotlin.ir.declarations.*
import org.jetbrains.kotlin.ir.symbols.IrPropertySymbol
import org.jetbrains.kotlin.ir.symbols.IrSimpleFunctionSymbol
import org.jetbrains.kotlin.ir.symbols.UnsafeDuringIrConstructionAPI
import org.jetbrains.kotlin.ir.types.classOrNull
import org.jetbrains.kotlin.ir.util.hasAnnotation
import org.jetbrains.kotlin.ir.util.resolveFakeOverrideMaybeAbstract
import org.jetbrains.kotlin.lua.ast.*
import org.jetbrains.kotlin.util.OperatorNameConventions

/** Native aliases are resolved after Kotlin overrides. Internal dispatch never depends on Lua arity. */
@OptIn(UnsafeDuringIrConstructionAPI::class)
internal class LuaMemberExports(private val protocolKeys: Set<String>) {
    private val contracts = mutableMapOf<IrSimpleFunctionSymbol, Map<String, IrSimpleFunction>>()
    private val bindings = mutableListOf<Binding>()

    private class Binding(val slot: LuaIndex, val body: LuaIndex, val contract: IrSimpleFunction)

    private val fields = mutableMapOf<IrPropertySymbol, String>()
    private val accessors = mutableMapOf<IrSimpleFunctionSymbol, String>()

    private val classKeys = mutableMapOf<IrClass, MutableSet<String>>()
    val factories = mutableMapOf<IrConstructor, String>()

    fun reserveClassKey(owner: IrClass, name: String) {
        if (!classKeys.getOrPut(owner) { mutableSetOf() }.add(name)) {
            throw LuaCodegenException("Duplicate Lua class member '$name'.")
        }
    }

    fun collect(klass: IrClass, reserved: MutableSet<String>) {
        if (!klass.isExported()) return
        for (member in klass.declarations) {
            when (member) {
                is IrConstructor -> {
                    if (member.visibility != DescriptorVisibilities.PUBLIC || member.hasAnnotation(luaIgnore)) continue
                    val name = member.explicitLuaName() ?: continue
                    if (klass.modality == Modality.ABSTRACT || klass.modality == Modality.SEALED) continue
                    if (member.isPrimary) throw LuaCodegenException("Use @LuaName on a secondary constructor or the class itself.")
                    reserveClassKey(klass, name)
                    reserved += name
                    factories[member] = name
                }
                is IrSimpleFunction -> reserved += member.explicitLuaName() ?: member.name.asString()
                is IrProperty -> {
                    if (member.isFakeOverride || member.visibility != DescriptorVisibilities.PUBLIC || member.hasAnnotation(luaIgnore)) continue
                    member.forEachLuaExport { key, operation ->
                        reserved += key
                        when (operation) {
                            is IrProperty -> fields[operation.symbol] = key
                            is IrSimpleFunction -> accessors[operation.symbol] = key
                        }
                    }
                }
            }
        }
    }

    inner class Scope(val klass: IrClass) {
        val exported = klass.isExported()
        private val used = mutableSetOf<String>()

        private val operators = mutableSetOf<String>()

        fun arithmeticHook(function: IrSimpleFunction): String? {
            if (function.symbol !in contracts || !function.isOperator) return null
            val hook = when (function.name) {
                OperatorNameConventions.PLUS -> "__add"
                OperatorNameConventions.MINUS -> "__sub"
                OperatorNameConventions.TIMES -> "__mul"
                OperatorNameConventions.DIV -> "__div"
                OperatorNameConventions.REM -> "__mod"
                OperatorNameConventions.UNARY_MINUS -> "__unm"
                else -> return null
            }
            if (function.parameters.size != (if (hook == "__unm") 1 else 2)) return null
            if (!operators.add(hook)) throw LuaCodegenException("Ambiguous Lua operator '$hook' in '${klass.name}'.")
            return hook
        }

        fun orderingContract(function: IrSimpleFunction): IrSimpleFunction? {
            if (function.name != OperatorNameConventions.COMPARE_TO || !function.isOperator) return null
            val contract = contracts[function.symbol]?.values?.firstOrNull { candidate ->
                candidate.parameters.size == 2 && candidate.parameters.last().type.classOrNull?.owner == candidate.parent
            } ?: return null
            if (!operators.add("__lt")) throw LuaCodegenException("Ambiguous Lua ordering in '${klass.name}'.")
            return contract
        }

        fun reserve(key: String) {
            if (key in protocolKeys || key in setOf("equals", "hashCode", "toString")) {
                throw LuaCodegenException("Reserved Lua member '$key' in '${klass.name}'.")
            }
            if (!used.add(key)) throw LuaCodegenException("Duplicate Lua member '$key' in '${klass.name}'.")
        }

        fun field(property: IrProperty): String? {
            val inherited = property.overriddenSymbols.firstNotNullOfOrNull { fields[it] }
            if (inherited != null) fields[property.symbol] = inherited
            return fields[property.symbol]?.also(::reserve)
        }

        fun method(function: IrSimpleFunction) {
            val inherited = function.overriddenSymbols.flatMap { contracts[it].orEmpty().entries }
            val target = function.resolveFakeOverrideMaybeAbstract() ?: function
            val names = when {
                inherited.isNotEmpty() -> {
                    if (!function.isFakeOverride && function.explicitLuaName() != null) {
                        throw LuaCodegenException("Cannot rename an inherited Lua operation '${function.name}'.")
                    }
                    inherited.associate { it.key to it.value }
                }
                !exported || function.visibility != DescriptorVisibilities.PUBLIC || target.hasAnnotation(luaIgnore) -> return
                function.correspondingPropertySymbol != null -> {
                    val name = accessors[function.symbol] ?: return
                    if (target.correspondingPropertySymbol in fields) return
                    mapOf(name to target)
                }
                else -> mapOf((target.explicitLuaName() ?: function.name.asString()) to target)
            }
            if (function.isInline && function.typeParameters.any { it.isReified }) {
                unsupported("export of reified member ${function.name}")
            }
            names.keys.forEach(::reserve)
            contracts[function.symbol] = names
        }
    }

    fun bind(function: IrSimpleFunction, mt: LuaName, body: LuaIndex) {
        for ([name, contract] in contracts[function.symbol].orEmpty()) {
            val slot = LuaIndex(mt, LuaStringLiteral(name.encodeToByteArray()))
            bindings += Binding(slot, body, contract)
        }
    }

    // KL-037. Reuse the companion's exported operations and their call adapters.
    // Only construction owns the class metatable's __call, even for a forwarded invoke.
    fun staticForwarders(companion: IrClass, owner: LuaName, instance: LuaCall): List<LuaStatement> = buildList {
        val klass = companion.parent as IrClass
        val self = LuaName("self")
        fun destination(name: String): LuaIndex {
            reserveClassKey(klass, name)
            return LuaIndex(owner, LuaStringLiteral(name.encodeToByteArray()))
        }

        fun forward(function: IrSimpleFunction) {
            for (name in contracts[function.symbol].orEmpty().keys) {
                val slot = destination(name)
                val method = LuaName("method")
                val body = LuaBlock(
                    listOf(LuaLocalVariable(self, instance), LuaLocalVariable(method, LuaIndex(self, slot.key))),
                    LuaReturn(LuaCall(method, listOf(self, LuaVararg))),
                )
                add(LuaFunctionAssignment(slot, emptyList(), body, isVararg = true))
            }
        }

        for (member in companion.declarations) {
            if (!member.hasAnnotation(luaStatic) || member.hasAnnotation(luaIgnore)) continue
            when (member) {
                is IrSimpleFunction -> forward(member)
                is IrProperty -> {
                    val field = fields[member.symbol]
                    if (field == null) {
                        member.getter?.let(::forward)
                        member.publicSetter?.let(::forward)
                        continue
                    }
                    // A stored companion property has no callable accessors to forward.
                    val [read, write] = member.luaAccessorNames()
                    val storage = LuaIndex(self, LuaStringLiteral(field.encodeToByteArray()))
                    val initialize = LuaLocalVariable(self, instance)
                    add(LuaFunctionAssignment(destination(read), emptyList(), LuaBlock(listOf(initialize), LuaReturn(storage))))
                    if (member.publicSetter != null) {
                        val value = LuaName("value")
                        val body = LuaBlock(listOf(initialize, LuaIndexAssignment(storage, value)))
                        add(LuaFunctionAssignment(destination(write), listOf(value), body))
                    }
                }
            }
        }
    }

    fun generate(defaultProvider: (IrValueParameter) -> LuaName): List<LuaStatement> = bindings.map {
        val method = LuaName("method")
        val adapter = exportAdapter(it.contract, method, defaultProvider)
        if (adapter == null) {
            LuaIndexAssignment(it.slot, it.body)
        } else {
            // Keep the implementation lookup inside the adapter. A local in an enclosing
            // do block would still occupy a register in the module initializer.
            val body = adapter.body.copy(statements = listOf(LuaLocalVariable(method, it.body)) + adapter.body.statements)
            LuaFunctionAssignment(it.slot, adapter.parameters, body, isVararg = true)
        }
    }
}
