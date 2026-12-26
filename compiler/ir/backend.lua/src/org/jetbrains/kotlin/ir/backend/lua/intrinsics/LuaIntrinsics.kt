/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.intrinsics

import org.jetbrains.kotlin.ir.backend.lua.BackendLuaSymbols
import org.jetbrains.kotlin.ir.backend.lua.runtime.LuaBuiltIns
import org.jetbrains.kotlin.ir.expressions.IrCall
import org.jetbrains.kotlin.ir.expressions.IrConst
import org.jetbrains.kotlin.ir.symbols.IrClassSymbol
import org.jetbrains.kotlin.ir.symbols.IrSimpleFunctionSymbol
import org.jetbrains.kotlin.ir.types.classOrNull
import org.jetbrains.kotlin.ir.types.isInt
import org.jetbrains.kotlin.ir.types.makeNotNull
import org.jetbrains.kotlin.ir.util.isFunction
import org.jetbrains.kotlin.ir.util.isFunctionMarker
import org.jetbrains.kotlin.lua.ast.*
import org.jetbrains.kotlin.lua.ast.LuaBinaryOperator.*

internal class LuaIntrinsics(private val symbols: BackendLuaSymbols, private val classes: Set<IrClassSymbol>) {
    fun statementCallee(symbol: IrSimpleFunctionSymbol): LuaName? =
        if (symbol in symbols.printlnSymbols) LuaBuiltIns.print else null

    private val comparisons = with(symbols.builtIns) {
        mapOf(
            lessFunByOperandType.getValue(intClass) to LT,
            lessOrEqualFunByOperandType.getValue(intClass) to LE,
            greaterFunByOperandType.getValue(intClass) to GT,
            greaterOrEqualFunByOperandType.getValue(intClass) to GE,
        )
    }

    fun translate(call: IrCall, arguments: List<LuaExpression>): LuaExpression? {
        val symbol = call.symbol
        comparisons[symbol]?.let { return LuaBinaryOperation(it, arguments[0], arguments[1]) }
        return when (symbol) {
            symbols.builtIns.eqeqeqSymbol, symbols.builtIns.eqeqSymbol -> {
                if (symbol == symbols.builtIns.eqeqeqSymbol && call.arguments.any {
                        it?.type?.isFunction() == true || it?.type?.isFunctionMarker() == true
                    }) {
                    return LuaCall(LuaBuiltIns.rawequal, arguments)
                }
                // Emitted classes cannot yet override Any.equals.
                if (call.arguments.all { it?.type?.classOrNull in classes }) return LuaCall(LuaBuiltIns.rawequal, arguments)
                if (call.arguments.all { symbols.isSupportedArray(it?.type?.classOrNull) }) {
                    return LuaCall(LuaBuiltIns.rawequal, arguments)
                }
                val nullCheck = call.arguments.any { it is IrConst && it.value == null }
                val intEquality = symbol == symbols.builtIns.eqeqSymbol && call.arguments.all { it?.type?.makeNotNull()?.isInt() == true }
                if (!nullCheck && !intEquality) return null
                LuaBinaryOperation(EQ, arguments[0], arguments[1])
            }
            symbols.builtIns.booleanNotSymbol -> {
                val operand = arguments.single()
                if (operand is LuaBinaryOperation && operand.operator == EQ) operand.copy(operator = NEQ)
                else LuaUnaryOperation(LuaUnaryOperator.NOT, operand)
            }
            symbols.builtIns.intPlusSymbol -> normalizeInt(LuaBinaryOperation(ADD, arguments[0], arguments[1]))
            symbols.intMinus -> normalizeInt(LuaBinaryOperation(SUB, arguments[0], arguments[1]))
            symbols.intUnaryMinus -> normalizeInt(LuaUnaryOperation(LuaUnaryOperator.NEGATE, arguments.single()))
            symbols.intInc -> normalizeInt(LuaBinaryOperation(ADD, arguments.single(), LuaIntegerLiteral(1)))
            symbols.intDec -> normalizeInt(LuaBinaryOperation(SUB, arguments.single(), LuaIntegerLiteral(1)))
            else -> null
        }
    }

    // Lua floor division and modulo disagree with Kotlin on negative operands.
    // modf truncates toward zero. Normalization selects its first result and
    // handles MIN_VALUE / -1. Adding zero canonicalizes the sign of a zero remainder.
    fun divideInt(left: LuaExpression, right: LuaExpression, remainder: Boolean): LuaExpression {
        val math = LuaName("math")
        if (remainder) {
            val result = LuaCall(LuaName("fmod"), listOf(left, right), qualifier = math)
            return LuaBinaryOperation(ADD, result, LuaIntegerLiteral(0))
        }
        val quotient = LuaBinaryOperation(DIV, left, right)
        return normalizeInt(LuaCall(LuaName("modf"), listOf(quotient), qualifier = math))
    }

    // Drop the high-by-high term, a multiple of 2^32. Each retained
    // product is at most 2^47 in magnitude, so their sum is exact in binary64.
    fun multiplyInt(left: LuaName, right: LuaName): LuaExpression {
        val word = LuaIntegerLiteral(1L shl 16)
        val lowLeft = LuaBinaryOperation(MOD, left, word)
        val lowRight = LuaBinaryOperation(MOD, right, word)
        val highLeft = LuaBinaryOperation(SUB, left, lowLeft)
        val first = LuaBinaryOperation(MUL, lowLeft, right)
        val second = LuaBinaryOperation(MUL, highLeft, lowRight)
        return normalizeInt(LuaBinaryOperation(ADD, first, second))
    }

    // Addition, subtraction and negation are exact in binary64 before signed 32-bit normalization.
    private fun normalizeInt(value: LuaExpression): LuaExpression {
        val bias = LuaIntegerLiteral(1L shl 31)
        val shifted = LuaBinaryOperation(ADD, value, bias)
        return LuaBinaryOperation(SUB, LuaBinaryOperation(MOD, shifted, LuaIntegerLiteral(1L shl 32)), bias)
    }
}
