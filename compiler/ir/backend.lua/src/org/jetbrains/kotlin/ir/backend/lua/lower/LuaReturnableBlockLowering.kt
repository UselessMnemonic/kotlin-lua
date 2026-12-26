/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.lower

import org.jetbrains.kotlin.backend.common.FileLoweringPass
import org.jetbrains.kotlin.backend.common.IrElementTransformerVoidWithContext
import org.jetbrains.kotlin.backend.common.LoweringContext
import org.jetbrains.kotlin.backend.common.lower.createIrBuilder
import org.jetbrains.kotlin.backend.common.lower.irBlock
import org.jetbrains.kotlin.backend.common.lower.irComposite
import org.jetbrains.kotlin.ir.builders.*
import org.jetbrains.kotlin.ir.declarations.IrFile
import org.jetbrains.kotlin.ir.expressions.*
import org.jetbrains.kotlin.ir.symbols.IrReturnableBlockSymbol
import org.jetbrains.kotlin.ir.types.isUnit

/** Like ReturnableBlockTransformer, use a one-shot loop only for early exits.
 * Lua's LoweringContext has no boxed Unit value. Unit blocks need no result slot.
 */
internal class LuaReturnableBlockLowering(private val context: LoweringContext) : FileLoweringPass {
    override fun lower(irFile: IrFile) {
        irFile.transformChildren(Transformer(), null)
    }

    private inner class Transformer : IrElementTransformerVoidWithContext() {
        private val exits = mutableMapOf<IrReturnableBlockSymbol, (IrReturn) -> IrExpression>()

        override fun visitReturn(expression: IrReturn): IrExpression {
            expression.transformChildrenVoid()
            return exits[expression.returnTargetSymbol]?.invoke(expression) ?: expression
        }

        override fun visitContainerExpression(expression: IrContainerExpression): IrExpression {
            if (expression !is IrReturnableBlock) return super.visitContainerExpression(expression)
            val builder = context.createIrBuilder(currentScope!!.scope.scopeOwnerSymbol, expression.startOffset, expression.endOffset)
            val body = expression.statements.singleOrNull() as? IrInlinedFunctionBlock ?: expression
            val tail = (body.statements.lastOrNull() as? IrReturn)?.takeIf { it.returnTargetSymbol == expression.symbol }
            val loop by lazy { builder.irDoWhile().apply { condition = builder.irBoolean(false) } }
            val result by lazy {
                builder.scope.createTemporaryVariableDeclaration(
                    expression.type, "result", isMutable = true, startOffset = expression.startOffset, endOffset = expression.endOffset
                )
            }
            fun store(value: IrExpression) = if (expression.type.isUnit()) value else builder.irSet(result.symbol, value)

            var earlyExit = false
            exits[expression.symbol] = { jump ->
                if (jump === tail) {
                    if (earlyExit) store(jump.value) else jump.value
                } else {
                    earlyExit = true
                    builder.irComposite(jump) {
                        +store(jump.value)
                        +irBreak(loop)
                    }
                }
            }
            expression.transformChildrenVoid()
            exits.remove(expression.symbol)
            val unit = context.irBuiltIns.unitType
            if (body !== expression && earlyExit) body.type = unit
            if (!earlyExit) return builder.irBlock(expression) { expression.statements.forEach { +it } }
            loop.body = builder.irBlock(expression, resultType = unit) { expression.statements.forEach { +it } }
            return builder.irBlock(expression) {
                if (!expression.type.isUnit()) +result
                +loop
                if (!expression.type.isUnit()) +irGet(result)
            }
        }
    }
}
