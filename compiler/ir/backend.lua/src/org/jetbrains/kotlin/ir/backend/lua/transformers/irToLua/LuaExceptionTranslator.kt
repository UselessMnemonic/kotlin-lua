/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.transformers.irToLua

import org.jetbrains.kotlin.ir.IrElement
import org.jetbrains.kotlin.ir.backend.lua.runtime.LuaBuiltIns
import org.jetbrains.kotlin.ir.declarations.IrFunction
import org.jetbrains.kotlin.ir.expressions.*
import org.jetbrains.kotlin.ir.visitors.IrVisitorVoid
import org.jetbrains.kotlin.ir.visitors.acceptChildrenVoid
import org.jetbrains.kotlin.lua.ast.*

/** KL-038. Protect the operation, then dispatch on status while forwarding the entire result list. */
internal class LuaExceptionTranslator(private val freshName: () -> LuaName) {
    // The level argument both suppresses Lua's location prefix and adjusts the operand to one result.
    fun raise(value: LuaExpression): LuaCall = LuaCall(LuaBuiltIns.error, listOf(value, LuaIntegerLiteral(0)))

    fun translate(
        expression: IrTry,
        output: MutableList<LuaStatement>,
        tailPosition: Boolean,
        bindCatch: (IrCatch, LuaName) -> LuaExpression?,
        body: (IrExpression) -> LuaBlock,
        cleanup: (IrExpression) -> LuaBlock,
    ): LuaCall {
        checkJumps(expression, tailPosition)
        fun protect(operation: LuaBlock, finish: (LuaName) -> LuaBlock): LuaCall {
            val run = freshName()
            val resume = freshName()
            val ok = freshName()
            output += LuaLocalFunction(run, emptyList(), operation)
            output += LuaLocalFunction(resume, listOf(ok), finish(ok), isVararg = true)
            return LuaCall(resume, listOf(LuaCall(LuaBuiltIns.pcall, listOf(run))))
        }

        val operation = body(expression.tryResult)
        val handled = if (expression.catches.isEmpty()) null else protect(operation) { ok ->
            val success = LuaIf(ok, LuaBlock(emptyList(), LuaReturn(LuaVararg)))
            val error = freshName()
            val rethrow = LuaBlock(listOf(LuaCallStatement(raise(error))))
            val dispatch = expression.catches.foldRight(rethrow) { handler, otherwise ->
                val matches = bindCatch(handler, error)
                val branch = body(handler.result)
                if (matches == null) branch else LuaBlock(listOf(LuaIf(matches, branch, otherwise)))
            }
            dispatch.copy(statements = listOf(success, LuaLocalVariable(error, LuaVararg)) + dispatch.statements)
        }

        val finalizer = expression.finallyExpression ?: return requireNotNull(handled)
        // A handler failure must reach cleanup without re-entering the same catch group.
        val pending = if (handled == null) operation else LuaBlock(emptyList(), LuaReturn(handled))
        return protect(pending) { ok ->
            val rethrow = LuaIf(
                LuaUnaryOperation(LuaUnaryOperator.NOT, ok),
                LuaBlock(listOf(LuaCallStatement(raise(LuaVararg)))),
            )
            val block = cleanup(finalizer)
            if (block.returnStatement != null) block else LuaBlock(block.statements + rethrow, LuaReturn(LuaVararg))
        }
    }

    // TODO: Carry escaping jumps separately from errors and ordinary results across protected calls.
    private fun checkJumps(expression: IrTry, tailPosition: Boolean) {
        expression.acceptChildrenVoid(object : IrVisitorVoid() {
            private val loops = mutableSetOf<IrLoop>()

            override fun visitElement(element: IrElement) = element.acceptChildrenVoid(this)

            // A nested function owns its returns and loops, even inside a protected expression.
            override fun visitFunction(declaration: IrFunction) {}

            override fun visitLoop(loop: IrLoop) {
                loops += loop
                loop.acceptChildrenVoid(this)
            }

            override fun visitBreakContinue(jump: IrBreakContinue) {
                if (jump.loop !in loops) unsupported("loop jump across a protected call")
            }

            override fun visitReturn(expression: IrReturn) {
                if (!tailPosition) unsupported("return across a non-tail protected call")
                expression.acceptChildrenVoid(this)
            }
        })
    }
}
