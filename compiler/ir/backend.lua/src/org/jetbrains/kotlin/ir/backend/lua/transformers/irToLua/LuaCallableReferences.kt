/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.transformers.irToLua

import org.jetbrains.kotlin.ir.backend.lua.runtime.LuaBuiltIns
import org.jetbrains.kotlin.ir.backend.lua.runtime.LuaRuntime
import org.jetbrains.kotlin.ir.declarations.IrDeclarationOrigin
import org.jetbrains.kotlin.ir.declarations.IrLocalDelegatedProperty
import org.jetbrains.kotlin.ir.expressions.IrRichFunctionReference
import org.jetbrains.kotlin.ir.symbols.IrPropertySymbol
import org.jetbrains.kotlin.ir.symbols.IrSymbol
import org.jetbrains.kotlin.ir.symbols.UnsafeDuringIrConstructionAPI
import org.jetbrains.kotlin.ir.types.classOrNull
import org.jetbrains.kotlin.lua.ast.*
import org.jetbrains.kotlin.lua.ast.LuaBinaryOperator.*

@OptIn(UnsafeDuringIrConstructionAPI::class)
internal class LuaCallableReferences(private val runtime: LuaRuntime) {
    // Intern the invariant part once per link. Names alone cannot distinguish overloads.
    private data class Shape(
        val declaration: IrSymbol,
        val arity: Int,
        val boundCount: Int,
        val unitConversion: Boolean = false,
        val varargConversion: Boolean = false,
        val suspendConversion: Boolean = false,
    )

    private val shapes = mutableMapOf<Shape, Int>()

    fun isNotEmpty(): Boolean = shapes.isNotEmpty()

    fun function(value: IrRichFunctionReference, name: String, invoke: LuaName, captures: List<LuaName>): LuaCall {
        // Like WebCallableReferenceLowering.getId, identify a fun interface constructor
        // by the interface itself. Each reference has a separate synthetic adapter.
        val declaration = if (value.invokeFunction.origin == IrDeclarationOrigin.ADAPTER_FOR_FUN_INTERFACE_CONSTRUCTOR) {
            requireNotNull(value.invokeFunction.returnType.classOrNull)
        } else requireNotNull(value.reflectionTargetSymbol)
        val shape = Shape(
            declaration, value.invokeFunction.parameters.size - captures.size, captures.size,
            value.hasUnitConversion, value.hasVarargConversion, value.hasSuspendConversion,
        )
        return reference(shape, name, invoke, captures)
    }

    fun property(symbol: IrPropertySymbol, getter: LuaName, setter: LuaName?, receivers: Int, captures: List<LuaName>): LuaCall =
        reference(Shape(symbol, receivers, captures.size), symbol.owner.name.asString(), getter, captures, setter, LuaIntegerLiteral(receivers.toLong()))

    fun localProperty(property: IrLocalDelegatedProperty, accessor: LuaName): LuaCall =
        reference(
            Shape(property.symbol, 0, 0), property.name.asString(), accessor, emptyList(),
            setter = accessor.takeIf { property.isVar }, receivers = LuaIntegerLiteral(0),
        )

    private fun reference(
        shape: Shape, name: String, invoke: LuaName, captures: List<LuaName>,
        setter: LuaName? = null, receivers: LuaExpression = LuaNilLiteral,
    ): LuaCall {
        val id = shapes.getOrPut(shape) { shapes.size + 1 }
        // The last occupied position is explicit because any bound value may be nil.
        val fields = listOf(
            LuaStringLiteral(name.encodeToByteArray()), setter ?: LuaNilLiteral, invoke, receivers,
            LuaIntegerLiteral(id.toLong()), LuaIntegerLiteral(6L + captures.size),
        ) + captures
        return LuaCall(LuaBuiltIns.setmetatable, listOf(LuaTableLiteral(fields), runtime.callableMT))
    }

    fun methods(classes: LuaClassGenerator, erasedEquals: LuaName?, erasedHash: LuaName?): List<LuaStatement> = buildList {
        val mt = runtime.callableMT
        val self = LuaName("self")
        val other = LuaName("other")
        val index = LuaName("i")
        val left = LuaName("left")
        val right = LuaName("right")
        val different = LuaBlock(emptyList(), LuaReturn(LuaBooleanLiteral(false)))
        fun shape(value: LuaName) = LuaIndex(value, LuaIntegerLiteral(5))
        fun boundValues(body: List<LuaStatement>) =
            LuaNumericFor(index, LuaIntegerLiteral(7), LuaIndex(self, LuaIntegerLiteral(6)), null, LuaBlock(body))

        val compare = buildList {
            add(LuaLocalVariable(left, LuaIndex(self, index)))
            add(LuaLocalVariable(right, LuaIndex(other, index)))
            val fallback = erasedEquals ?: LuaBuiltIns.rawequal
            val method = if (classes.hasOverrides(classes.equalsMethod)) {
                LuaName("method").also { add(LuaLocalVariable(it, classes.lookup(left, classes.equalsMethod, fallback))) }
            } else fallback
            add(LuaIf(LuaUnaryOperation(LuaUnaryOperator.NOT, LuaCall(method, listOf(left, right))), different))
        }
        if (classes.hasOverrides(classes.equalsMethod)) add(classes.registerCallableMetatable(mt))
        val matches = LuaCall(LuaBuiltIns.rawequal, listOf(LuaCall(LuaBuiltIns.getmetatable, listOf(other)), mt))
        val equals = LuaBlock(listOf(
            LuaIf(LuaUnaryOperation(LuaUnaryOperator.NOT, matches), different),
            LuaIf(LuaBinaryOperation(NEQ, shape(self), shape(other)), different),
            boundValues(compare),
        ), LuaReturn(LuaBooleanLiteral(true)))
        add(LuaFunctionAssignment(LuaIndex(mt, classes.equalsMethod.key), listOf(self, other), equals))

        // As with Any.hashCode, hashing bound values requires the Lua runtime KLIB.
        if (erasedHash != null) {
            val hash = LuaName("hash")
            val element = LuaCall(erasedHash, listOf(LuaIndex(self, index), runtime.tableHashCode))
            val next = LuaBinaryOperation(ADD, LuaBinaryOperation(MUL, hash, LuaIntegerLiteral(31)), element)
            val body = LuaBlock(listOf(
                LuaLocalVariable(hash, shape(self)),
                boundValues(listOf(LuaAssignment(hash, LuaBinaryOperation(MOD, next, LuaIntegerLiteral(1L shl 32))))),
                LuaIf(LuaBinaryOperation(GE, hash, LuaIntegerLiteral(1L shl 31)),
                    LuaBlock(emptyList(), LuaReturn(LuaBinaryOperation(SUB, hash, LuaIntegerLiteral(1L shl 32))))),
            ), LuaReturn(hash))
            add(LuaFunctionAssignment(LuaIndex(mt, classes.hashMethod.key), listOf(self), body))
        }
    }
}
