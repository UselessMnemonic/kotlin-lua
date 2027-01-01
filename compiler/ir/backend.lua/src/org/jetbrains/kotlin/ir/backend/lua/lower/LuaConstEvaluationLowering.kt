/*
 * Copyright 2010-2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.lower

import org.jetbrains.kotlin.backend.common.FileLoweringPass
import org.jetbrains.kotlin.backend.common.ir.evaluation.evaluate
import org.jetbrains.kotlin.config.CommonConfigurationKeys
import org.jetbrains.kotlin.ir.backend.lua.LuaBackendContext
import org.jetbrains.kotlin.ir.declarations.IrFile
import org.jetbrains.kotlin.ir.expressions.IrExpression
import org.jetbrains.kotlin.ir.visitors.IrTransformer

// As in JS, fold constants after inlining without folding floating-point arithmetic.
internal class LuaConstEvaluationLowering(private val context: LuaBackendContext) : FileLoweringPass {
    private val inlineConstTracker = context.configuration[CommonConfigurationKeys.INLINE_CONST_TRACKER]

    override fun lower(irFile: IrFile) {
        irFile.transform(object : IrTransformer<Nothing?>() {
            override fun visitExpression(expression: IrExpression, data: Nothing?): IrExpression {
                val superResult = super.visitExpression(expression, data)
                val evaluateResult = evaluate(
                    superResult,
                    irFile,
                    context.irBuiltIns,
                    inlineConstTracker,
                    isFloatingPointOptimizationEnabled = false,
                )
                return evaluateResult ?: superResult
            }
        }, null)
    }
}
