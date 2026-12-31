/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.transformers.irToLua

import org.jetbrains.kotlin.ir.backend.lua.runtime.LuaBuiltIns
import org.jetbrains.kotlin.ir.declarations.IrDeclarationParent
import org.jetbrains.kotlin.ir.declarations.IrSimpleFunction
import org.jetbrains.kotlin.ir.symbols.IrSimpleFunctionSymbol
import org.jetbrains.kotlin.lua.ast.*

/** KL-039. A file or class has a pending initializer, no entry while running or complete, or a persistent failure. */
internal class LuaFileInitializers {
    private val pending = LuaName("pendingFiles")
    private val failures = LuaName("fileFailures")
    private val ensure = LuaName("initializeFile")
    private val guards = mutableMapOf<IrDeclarationParent, LuaCall>()
    private val ids = mutableMapOf<IrSimpleFunctionSymbol, LuaIntegerLiteral>()

    val symbols: Set<IrSimpleFunctionSymbol> get() = ids.keys

    fun register(function: IrSimpleFunction) {
        val id = LuaIntegerLiteral(ids.size + 1L)
        ids[function.symbol] = id
        guards[function.parent] = LuaCall(ensure, listOf(id))
    }

    fun guard(owner: IrDeclarationParent): LuaCall? = guards[owner]

    fun target(symbol: IrSimpleFunctionSymbol): LuaIndex = LuaIndex(pending, ids.getValue(symbol))

    fun call(symbol: IrSimpleFunctionSymbol): LuaCall? = ids[symbol]?.let { LuaCall(ensure, listOf(it)) }

    fun declarations(): List<LuaStatement> {
        if (ids.isEmpty()) return emptyList()
        val id = LuaName("id")
        val init = LuaName("init")
        val state = LuaIndex(pending, id)
        val failure = LuaIndex(failures, id)
        val ok = LuaName("ok")
        val error = LuaName("err")
        val failed = LuaBooleanLiteral(false)
        val rethrow = LuaCallStatement(LuaCall(LuaBuiltIns.error, listOf(failure, LuaIntegerLiteral(0))))
        val body = listOf(
            LuaLocalVariable(init, state),
            LuaIf(LuaBinaryOperation(LuaBinaryOperator.EQ, init, LuaNilLiteral), LuaBlock(emptyList(), LuaReturn())),
            LuaIf(LuaBinaryOperation(LuaBinaryOperator.EQ, init, failed), LuaBlock(listOf(rethrow))),
            LuaIndexAssignment(state, LuaNilLiteral),
            LuaLocalVariable(ok, LuaNilLiteral),
            LuaLocalVariable(error, LuaNilLiteral),
            LuaMultipleAssignment(listOf(ok, error), LuaCall(LuaBuiltIns.pcall, listOf(init))),
            LuaIf(LuaUnaryOperation(LuaUnaryOperator.NOT, ok), LuaBlock(listOf(
                LuaIndexAssignment(state, failed),
                LuaIndexAssignment(failure, error),
                rethrow,
            ))),
        )
        return listOf(
            LuaLocalVariable(pending, LuaEmptyTable),
            LuaLocalVariable(failures, LuaEmptyTable),
            LuaLocalFunction(ensure, listOf(id), LuaBlock(body)),
        )
    }
}
