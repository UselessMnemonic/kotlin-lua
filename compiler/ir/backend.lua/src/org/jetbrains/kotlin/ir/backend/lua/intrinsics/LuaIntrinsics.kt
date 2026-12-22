/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.intrinsics

import org.jetbrains.kotlin.backend.common.extensions.DeclarationFinder
import org.jetbrains.kotlin.ir.IrBuiltIns
import org.jetbrains.kotlin.ir.backend.lua.runtime.LuaBuiltIns
import org.jetbrains.kotlin.ir.expressions.IrCall
import org.jetbrains.kotlin.ir.symbols.IrSimpleFunctionSymbol
import org.jetbrains.kotlin.ir.symbols.UnsafeDuringIrConstructionAPI
import org.jetbrains.kotlin.ir.types.isInt
import org.jetbrains.kotlin.ir.types.isNullableAny
import org.jetbrains.kotlin.ir.util.functions
import org.jetbrains.kotlin.lua.ast.*
import org.jetbrains.kotlin.lua.ast.LuaBinaryOperator.*
import org.jetbrains.kotlin.name.CallableId
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.name.Name
import org.jetbrains.kotlin.util.OperatorNameConventions

@OptIn(UnsafeDuringIrConstructionAPI::class)
internal class LuaIntrinsics(private val builtIns: IrBuiltIns, finder: DeclarationFinder) {
    private val printlnSymbols: Set<IrSimpleFunctionSymbol> by lazy {
        finder.findFunctions(CallableId(FqName("kotlin.io"), Name.identifier("println"))).filterTo(mutableSetOf()) {
            val parameters = it.owner.parameters
            parameters.isEmpty() || parameters.singleOrNull()?.type?.isNullableAny() == true
        }
    }

    fun statementCallee(symbol: IrSimpleFunctionSymbol): LuaName? =
        if (symbol in printlnSymbols) LuaBuiltIns.print else null

    private val comparisons = with(builtIns) {
        mapOf(
            lessFunByOperandType.getValue(intClass) to LT,
            lessOrEqualFunByOperandType.getValue(intClass) to LE,
            greaterFunByOperandType.getValue(intClass) to GT,
            greaterOrEqualFunByOperandType.getValue(intClass) to GE,
        )
    }

    private val intMinus: IrSimpleFunctionSymbol by lazy {
        builtIns.intClass.functions.single {
            it.owner.name == OperatorNameConventions.MINUS && it.owner.parameters[1].type.isInt()
        }
    }

    private val intUnaryMinus: IrSimpleFunctionSymbol by lazy {
        builtIns.intClass.functions.single { it.owner.name == OperatorNameConventions.UNARY_MINUS }
    }

    private val intInc: IrSimpleFunctionSymbol by lazy {
        builtIns.intClass.functions.single { it.owner.name == OperatorNameConventions.INC }
    }

    private val intDec: IrSimpleFunctionSymbol by lazy {
        builtIns.intClass.functions.single { it.owner.name == OperatorNameConventions.DEC }
    }

    fun translate(call: IrCall, arguments: List<LuaExpression>): LuaExpression? {
        val symbol = call.symbol
        comparisons[symbol]?.let { return LuaBinaryOperation(it, arguments[0], arguments[1]) }
        return when (symbol) {
            builtIns.eqeqSymbol -> {
                if (!call.arguments.all { it?.type?.isInt() == true }) return null
                LuaBinaryOperation(EQ, arguments[0], arguments[1])
            }
            builtIns.booleanNotSymbol -> LuaUnaryOperation(LuaUnaryOperator.NOT, arguments.single())
            builtIns.intPlusSymbol -> normalizeInt(LuaBinaryOperation(ADD, arguments[0], arguments[1]))
            intMinus -> normalizeInt(LuaBinaryOperation(SUB, arguments[0], arguments[1]))
            intUnaryMinus -> normalizeInt(LuaUnaryOperation(LuaUnaryOperator.NEGATE, arguments.single()))
            intInc -> normalizeInt(LuaBinaryOperation(ADD, arguments.single(), LuaIntegerLiteral(1)))
            intDec -> normalizeInt(LuaBinaryOperation(SUB, arguments.single(), LuaIntegerLiteral(1)))
            else -> null
        }
    }

    // Addition, subtraction and negation are exact in binary64 before signed 32-bit normalization.
    private fun normalizeInt(value: LuaExpression): LuaExpression {
        val bias = LuaIntegerLiteral(1L shl 31)
        val shifted = LuaBinaryOperation(ADD, value, bias)
        return LuaBinaryOperation(SUB, LuaBinaryOperation(MOD, shifted, LuaIntegerLiteral(1L shl 32)), bias)
    }
}
