/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.transformers.irToLua

import org.jetbrains.kotlin.ir.backend.lua.runtime.LuaBuiltIns
import org.jetbrains.kotlin.ir.declarations.IrClass
import org.jetbrains.kotlin.ir.declarations.IrDeclarationParent
import org.jetbrains.kotlin.ir.declarations.IrSimpleFunction
import org.jetbrains.kotlin.ir.symbols.IrSimpleFunctionSymbol
import org.jetbrains.kotlin.lua.ast.*

/** KL-039. A file or class has a pending initializer, no entry while running or complete, or a persistent failure. */
internal class LuaFileInitializers(val hasHandler: Boolean) {
    private class Initializer(val id: LuaIntegerLiteral, val guard: LuaCall)

    private val handler = LuaName("raise")
    private val pending = LuaName("pendingFiles")
    private val failures = LuaName("fileFailures")
    private val ensure = LuaName("initializeFile")
    private val guards = mutableMapOf<IrDeclarationParent, LuaCall>()
    private val initializers = mutableMapOf<IrSimpleFunctionSymbol, Initializer>()

    val symbols: Set<IrSimpleFunctionSymbol> get() = initializers.keys

    fun register(function: IrSimpleFunction) {
        val id = LuaIntegerLiteral(initializers.size + 1L)
        val owner = function.parent
        val name = (owner as? IrClass)?.let { LuaStringLiteral(it.name.asString().encodeToByteArray()) }
        val guard = LuaCall(ensure, listOfNotNull(id, name))
        guards[owner] = guard
        initializers[function.symbol] = Initializer(id, guard)
    }

    fun guard(owner: IrDeclarationParent): LuaCall? = guards[owner]

    fun target(symbol: IrSimpleFunctionSymbol): LuaIndex = LuaIndex(pending, initializers.getValue(symbol).id)

    fun call(symbol: IrSimpleFunctionSymbol): LuaCall? = initializers[symbol]?.guard

    fun bindFailureHandler(function: LuaName): LuaStatement =
        LuaIndexAssignment(LuaIndex(failures, LuaStringLiteral(handler.identifier.encodeToByteArray())), function)

    fun propagate(failure: LuaIndex, repeated: Boolean, name: LuaName, enumOnly: Boolean = false): List<LuaStatement> = buildList {
        if (hasHandler) {
            val raise = LuaCallStatement(LuaCall(handler, listOf(failure, LuaBooleanLiteral(repeated), name), qualifier = failures))
            // Ordinary object access shares the enum accessor but has no class initialization contract.
            add(if (enumOnly) LuaIf(name, LuaBlock(listOf(raise))) else raise)
        }
        add(LuaCallStatement(LuaCall(LuaBuiltIns.error, listOf(failure, LuaIntegerLiteral(0)))))
    }

    fun declarations(): List<LuaStatement> {
        val failureTable = LuaLocalVariable(failures, LuaEmptyTable)
        if (initializers.isEmpty()) return if (hasHandler) listOf(failureTable) else emptyList()
        val id = LuaName("id")
        val name = LuaName("className")
        val init = LuaName("init")
        val state = LuaIndex(pending, id)
        val failure = LuaIndex(failures, id)
        val ok = LuaName("ok")
        val error = LuaName("err")
        val failed = LuaBooleanLiteral(false)
        val body = listOf(
            LuaLocalVariable(init, state),
            LuaIf(LuaBinaryOperation(LuaBinaryOperator.EQ, init, LuaNilLiteral), LuaBlock(emptyList(), LuaReturn())),
            LuaIf(LuaBinaryOperation(LuaBinaryOperator.EQ, init, failed), LuaBlock(propagate(failure, true, name))),
            LuaIndexAssignment(state, LuaNilLiteral),
            LuaLocalVariable(ok, LuaNilLiteral),
            LuaLocalVariable(error, LuaNilLiteral),
            LuaMultipleAssignment(listOf(ok, error), LuaCall(LuaBuiltIns.pcall, listOf(init))),
            LuaIf(LuaUnaryOperation(LuaUnaryOperator.NOT, ok), LuaBlock(listOf(
                LuaIndexAssignment(state, failed),
                LuaIndexAssignment(failure, error),
            ) + propagate(failure, false, name))),
        )
        return listOf(
            LuaLocalVariable(pending, LuaEmptyTable),
            failureTable,
            LuaLocalFunction(ensure, listOf(id, name), LuaBlock(body)),
        )
    }
}
