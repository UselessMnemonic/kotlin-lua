/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.lower

import org.jetbrains.kotlin.backend.common.FileLoweringPass
import org.jetbrains.kotlin.backend.common.IrElementTransformerVoidWithContext
import org.jetbrains.kotlin.backend.common.ir.asInlinable
import org.jetbrains.kotlin.backend.common.ir.inline
import org.jetbrains.kotlin.backend.common.lower.createIrBuilder
import org.jetbrains.kotlin.backend.common.lower.irBlock
import org.jetbrains.kotlin.ir.backend.lua.LuaBackendContext
import org.jetbrains.kotlin.ir.backend.lua.LuaStatementOrigin
import org.jetbrains.kotlin.ir.builders.*
import org.jetbrains.kotlin.ir.declarations.IrFile
import org.jetbrains.kotlin.ir.expressions.IrCall
import org.jetbrains.kotlin.ir.expressions.IrConstructorCall
import org.jetbrains.kotlin.ir.expressions.IrExpression
import org.jetbrains.kotlin.ir.expressions.IrFunctionAccessExpression
import org.jetbrains.kotlin.ir.expressions.copyTypeArgumentsFrom
import org.jetbrains.kotlin.ir.symbols.UnsafeDuringIrConstructionAPI
import org.jetbrains.kotlin.ir.types.classOrNull
import org.jetbrains.kotlin.ir.types.isInt
import org.jetbrains.kotlin.ir.types.isNothing
import org.jetbrains.kotlin.ir.util.constructors

/** Adapt ArrayConstructorLowering to evaluate both arguments before allocation and retain the native numeric loop. */
@OptIn(UnsafeDuringIrConstructionAPI::class)
internal class LuaArrayConstructorLowering(private val backend: LuaBackendContext) : FileLoweringPass {
    override fun lower(irFile: IrFile) {
        irFile.transformChildren(Transformer(), null)
    }

    private inner class Transformer : IrElementTransformerVoidWithContext() {
        override fun visitConstructorCall(expression: IrConstructorCall): IrExpression {
            expression.transformChildrenVoid()
            return lowerArray(expression)
        }

        // Unsigned arrays expose the initializer overload as a top-level function.
        override fun visitCall(expression: IrCall): IrExpression {
            expression.transformChildrenVoid()
            return if (expression.symbol in backend.symbols.unsignedArrayInitializers) lowerArray(expression) else expression
        }

        private fun lowerArray(expression: IrFunctionAccessExpression): IrExpression {
            val builtIns = backend.irBuiltIns
            val arrayClass = expression.type.classOrNull ?: return expression
            if (!backend.symbols.isSupportedArray(arrayClass) || expression.arguments.size != 2) return expression
            val builder = backend.createIrBuilder(currentScope!!.scope.scopeOwnerSymbol)
            return builder.irBlock(expression) {
                val size = irTemporary(requireNotNull(expression.arguments[0]))
                val init = requireNotNull(expression.arguments[1])
                if (init.type.isNothing()) {
                    // As in ArrayConstructorLowering, there is no function to invoke.
                    // Keep the size evaluation before the non-returning argument.
                    +init
                    return@irBlock
                }
                val initializer = init.asInlinable(this)
                val allocation = if (arrayClass != builtIns.arrayClass) {
                    val ctor = arrayClass.constructors.single { it.owner.parameters.singleOrNull()?.type?.isInt() == true }
                    irCallConstructor(ctor, emptyList()).apply { origin = LuaStatementOrigin.ARRAY_INITIALIZATION }
                } else {
                    irCall(builtIns.arrayOfNulls, expression.type).apply { copyTypeArgumentsFrom(expression) }
                }
                allocation.arguments[0] = irGet(size)
                val array = irTemporary(allocation)
                +irBlock(origin = LuaStatementOrigin.ARRAY_INITIALIZATION) {
                    val index = irTemporary(irInt(0), isMutable = true)
                    +irWhile().apply {
                        condition = irCall(builtIns.lessFunByOperandType.getValue(builtIns.intClass)).apply {
                            arguments[0] = irGet(index)
                            arguments[1] = irGet(size)
                        }
                        body = irBlock {
                            val current = irTemporary(irGet(index))
                            +irCall(backend.symbols.arraySets.getValue(arrayClass)).apply {
                                arguments[0] = irGet(array)
                                arguments[1] = irGet(current)
                                arguments[2] = initializer.inline(parent, listOf(current))
                            }
                            +irSet(index.symbol, irCallOp(backend.symbols.intInc, index.type, irGet(index)))
                        }
                    }
                }
                +irGet(array)
            }
        }
    }
}
