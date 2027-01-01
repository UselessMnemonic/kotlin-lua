/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.lower

import org.jetbrains.kotlin.backend.common.FileLoweringPass
import org.jetbrains.kotlin.backend.common.IrElementTransformerVoidWithContext
import org.jetbrains.kotlin.backend.common.compilationException
import org.jetbrains.kotlin.backend.common.lower.createIrBuilder
import org.jetbrains.kotlin.ir.backend.lua.LuaBackendContext
import org.jetbrains.kotlin.ir.backend.lua.runtime.LuaRuntimeIntrinsic
import org.jetbrains.kotlin.ir.builders.irBlock
import org.jetbrains.kotlin.ir.builders.irCall
import org.jetbrains.kotlin.ir.declarations.IrFile
import org.jetbrains.kotlin.ir.declarations.IrModuleFragment
import org.jetbrains.kotlin.ir.declarations.IrSimpleFunction
import org.jetbrains.kotlin.ir.expressions.IrCall
import org.jetbrains.kotlin.ir.expressions.IrExpression
import org.jetbrains.kotlin.ir.symbols.UnsafeDuringIrConstructionAPI
import org.jetbrains.kotlin.ir.types.isNothing
import org.jetbrains.kotlin.ir.util.kotlinFqName
import org.jetbrains.kotlin.name.FqName

/** Mirrors KotlinNothingValueExceptionLowering using the linked Lua runtime symbol. */
@OptIn(UnsafeDuringIrConstructionAPI::class)
internal class LuaNothingValueExceptionLowering(private val backend: LuaBackendContext, modules: List<IrModuleFragment>) : FileLoweringPass {
    private val thrower by lazy {
        val name = FqName("kotlin.lua.internal.${LuaRuntimeIntrinsic.THROW_NOTHING_VALUE.functionName}")
        modules.asSequence().flatMap { it.files }.flatMap { it.declarations }
            .filterIsInstance<IrSimpleFunction>().singleOrNull { it.kotlinFqName == name }?.symbol
    }

    override fun lower(irFile: IrFile) {
        irFile.transformChildren(Transformer(), null)
    }

    private inner class Transformer : IrElementTransformerVoidWithContext() {
        override fun visitCall(expression: IrCall): IrExpression {
            val call = super.visitCall(expression)
            // LateinitLowering inserts this unconditional throw after runtime dependencies have been linked.
            if (!expression.type.isNothing() || expression.symbol == backend.lateinitThrower) return call
            val fail = thrower ?: compilationException("Missing throwKotlinNothingValueException in the Kotlin/Lua standard library", expression)
            val builder = backend.createIrBuilder(currentScope!!.scope.scopeOwnerSymbol, expression.startOffset, expression.endOffset)
            return builder.irBlock(resultType = expression.type) {
                +call
                +irCall(fail)
            }
        }
    }
}
