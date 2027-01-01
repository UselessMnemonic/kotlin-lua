/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.lower

import org.jetbrains.kotlin.backend.common.FileLoweringPass
import org.jetbrains.kotlin.backend.common.compilationException
import org.jetbrains.kotlin.ir.declarations.IrFile
import org.jetbrains.kotlin.ir.expressions.IrCall
import org.jetbrains.kotlin.ir.expressions.IrExpression
import org.jetbrains.kotlin.ir.expressions.IrSyntheticBody
import org.jetbrains.kotlin.ir.expressions.IrSyntheticBodyKind
import org.jetbrains.kotlin.ir.expressions.impl.IrCallImpl
import org.jetbrains.kotlin.ir.symbols.UnsafeDuringIrConstructionAPI
import org.jetbrains.kotlin.ir.types.getClass
import org.jetbrains.kotlin.ir.types.isString
import org.jetbrains.kotlin.ir.util.functions
import org.jetbrains.kotlin.ir.util.isEnumClass
import org.jetbrains.kotlin.ir.util.kotlinFqName
import org.jetbrains.kotlin.ir.visitors.IrElementTransformerVoid
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.utils.addToStdlib.assignFrom

private val ENUM_VALUES = FqName("kotlin.enumValues")
private val ENUM_VALUE_OF = FqName("kotlin.enumValueOf")

/** Like JS EnumIntrinsicsTransformer, resolve the concrete enum member after reified substitution. */
@OptIn(UnsafeDuringIrConstructionAPI::class)
internal class LuaEnumIntrinsicsLowering : FileLoweringPass, IrElementTransformerVoid() {
    override fun lower(irFile: IrFile) {
        irFile.transformChildren(this, null)
    }

    override fun visitCall(expression: IrCall): IrExpression {
        expression.transformChildren(this, null)
        // The common declaration can be linked through a different stub than the one returned by DeclarationFinder.
        val function = expression.symbol.owner
        if (!function.isInline || function.typeParameters.singleOrNull()?.isReified != true) return expression
        val name = function.kotlinFqName
        val kind = when {
            name == ENUM_VALUES && function.parameters.isEmpty() -> IrSyntheticBodyKind.ENUM_VALUES
            name == ENUM_VALUE_OF && function.parameters.singleOrNull()?.type?.isString() == true ->
                IrSyntheticBodyKind.ENUM_VALUEOF
            else -> return expression
        }
        val enum = expression.typeArguments.singleOrNull()?.getClass() ?: return expression
        if (!enum.isEnumClass) return expression
        val method = enum.functions.singleOrNull { (it.body as? IrSyntheticBody)?.kind == kind }
            ?: compilationException("Missing $kind in ${enum.name}", expression)
        return IrCallImpl(expression.startOffset, expression.endOffset, expression.type, method.symbol, origin = expression.origin).apply {
            arguments.assignFrom(expression.arguments)
        }
    }
}
