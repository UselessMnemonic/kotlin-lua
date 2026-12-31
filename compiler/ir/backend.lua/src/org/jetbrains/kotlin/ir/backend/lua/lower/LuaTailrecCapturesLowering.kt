/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.lower

import org.jetbrains.kotlin.backend.common.FileLoweringPass
import org.jetbrains.kotlin.backend.common.LoweringContext
import org.jetbrains.kotlin.backend.common.lower.AbstractVariableRemapper
import org.jetbrains.kotlin.backend.common.lower.createIrBuilder
import org.jetbrains.kotlin.ir.IrElement
import org.jetbrains.kotlin.ir.builders.irGet
import org.jetbrains.kotlin.ir.declarations.*
import org.jetbrains.kotlin.ir.expressions.IrBlockBody
import org.jetbrains.kotlin.ir.visitors.IrVisitorVoid
import org.jetbrains.kotlin.ir.visitors.acceptChildrenVoid
import org.jetbrains.kotlin.ir.visitors.transformChildrenVoid

// Lua keeps lambdas as nested functions. Capture each iteration's parameter values
// before TailrecLowering replaces the parameters with mutable loop variables.
internal class LuaTailrecCapturesLowering(private val context: LoweringContext) : FileLoweringPass {
    override fun lower(irFile: IrFile) {
        irFile.acceptChildrenVoid(object : IrVisitorVoid() {
            override fun visitElement(element: IrElement) = element.acceptChildrenVoid(this)

            override fun visitSimpleFunction(declaration: IrSimpleFunction) {
                if (declaration.isTailrec) snapshotCaptures(declaration)
                declaration.acceptChildrenVoid(this)
            }
        })
    }

    private fun snapshotCaptures(function: IrSimpleFunction) {
        val body = function.body as? IrBlockBody ?: return
        val builder = context.createIrBuilder(function.symbol, body.startOffset, body.endOffset)
        val captures = mutableMapOf<IrValueParameter, IrVariable>()
        val remapper = object : AbstractVariableRemapper() {
            override fun remapVariable(value: IrValueDeclaration): IrValueDeclaration? {
                if (value !is IrValueParameter || value.parent !== function) return null
                return captures.getOrPut(value) {
                    builder.scope.createTemporaryVariable(builder.irGet(value), nameHint = value.name.asString())
                }
            }
        }
        body.acceptChildrenVoid(object : IrVisitorVoid() {
            override fun visitElement(element: IrElement) = element.acceptChildrenVoid(this)

            override fun visitFunction(declaration: IrFunction) {
                declaration.transformChildrenVoid(remapper)
            }
        })
        body.statements.addAll(0, captures.values)
    }
}
