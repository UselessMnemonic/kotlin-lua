/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.intrinsics

import org.jetbrains.kotlin.ir.backend.lua.BackendLuaSymbols
import org.jetbrains.kotlin.ir.backend.lua.runtime.LuaBuiltIns
import org.jetbrains.kotlin.ir.backend.lua.runtime.LuaRuntime
import org.jetbrains.kotlin.ir.expressions.IrCall
import org.jetbrains.kotlin.ir.expressions.IrConst
import org.jetbrains.kotlin.ir.symbols.IrSimpleFunctionSymbol
import org.jetbrains.kotlin.ir.types.classOrNull
import org.jetbrains.kotlin.lua.ast.*
import org.jetbrains.kotlin.lua.ast.LuaBinaryOperator.*
import org.jetbrains.kotlin.lua.config.LuaTarget
import org.jetbrains.kotlin.name.Name
import org.jetbrains.kotlin.util.OperatorNameConventions

internal class LuaIntrinsics(
    private val symbols: BackendLuaSymbols,
    private val target: LuaTarget,
) {
    fun statementCallee(symbol: IrSimpleFunctionSymbol): LuaName? =
        if (symbol in symbols.printlnSymbols) LuaBuiltIns.print else null

    val longComparisons = with(symbols.builtIns) {
        mapOf(
            lessFunByOperandType.getValue(longClass) to LT,
            lessOrEqualFunByOperandType.getValue(longClass) to LE,
            greaterFunByOperandType.getValue(longClass) to GT,
            greaterOrEqualFunByOperandType.getValue(longClass) to GE,
        )
    }

    private val comparisons = with(symbols.builtIns) {
        buildMap {
            for (type in symbols.numberClasses + charClass) {
                if (type in symbols.floatingClasses) put(ieee754equalsFunByOperandType.getValue(type), EQ)
                put(lessFunByOperandType.getValue(type), LT)
                put(lessOrEqualFunByOperandType.getValue(type), LE)
                put(greaterFunByOperandType.getValue(type), GT)
                put(greaterOrEqualFunByOperandType.getValue(type), GE)
            }
        }
    }

    fun floatingConstant(value: Double): LuaExpression {
        val zero = LuaIntegerLiteral(0)
        val magnitude = when {
            // Invalid division may produce a negative NaN. Apply the Kotlin sign only once below.
            value.isNaN() -> LuaCall(LuaName("abs"), listOf(LuaBinaryOperation(DIV, zero, zero)), qualifier = LuaName("math"))
            value.isInfinite() -> LuaBinaryOperation(DIV, LuaIntegerLiteral(1), zero)
            else -> LuaNumberLiteral(kotlin.math.abs(value))
        }
        return if (value.toRawBits() < 0) negateFloating(magnitude) else magnitude
    }

    fun floatingPredicate(predicate: String, value: LuaName): LuaExpression {
        if (predicate == "isNaN") return LuaBinaryOperation(NEQ, value, value)
        val magnitude = LuaCall(LuaName("abs"), listOf(value), qualifier = LuaName("math"))
        return LuaBinaryOperation(if (predicate == "isInfinite") EQ else LT, magnitude, floatingConstant(Double.POSITIVE_INFINITY))
    }

    private fun negateFloating(value: LuaExpression): LuaExpression {
        // Lua 5.1 pools 0 and -0 as one constant. Form negative zero at runtime.
        if (target == LuaTarget.LUA_5_1 && value is LuaNumberLiteral && value.value == 0.0) {
            val huge = LuaIndex(LuaName("math"), LuaStringLiteral("huge".encodeToByteArray()))
            return LuaBinaryOperation(LuaBinaryOperator.DIV, LuaUnaryOperation(LuaUnaryOperator.NEGATE, LuaIntegerLiteral(1)), huge)
        }
        return LuaUnaryOperation(LuaUnaryOperator.NEGATE, value)
    }

    fun floatingOperation(operator: Name, arguments: List<LuaExpression>): LuaExpression? =
        when (operator) {
            OperatorNameConventions.PLUS -> LuaBinaryOperation(ADD, arguments[0], arguments[1])
            OperatorNameConventions.MINUS -> LuaBinaryOperation(SUB, arguments[0], arguments[1])
            OperatorNameConventions.TIMES -> LuaBinaryOperation(MUL, arguments[0], arguments[1])
            OperatorNameConventions.DIV -> LuaBinaryOperation(DIV, arguments[0], arguments[1])
            OperatorNameConventions.REM -> LuaCall(LuaName("fmod"), arguments, qualifier = LuaName("math"))
            OperatorNameConventions.UNARY_PLUS -> arguments.single()
            OperatorNameConventions.UNARY_MINUS -> negateFloating(arguments.single())
            OperatorNameConventions.INC -> LuaBinaryOperation(ADD, arguments.single(), LuaIntegerLiteral(1))
            OperatorNameConventions.DEC -> LuaBinaryOperation(SUB, arguments.single(), LuaIntegerLiteral(1))
            else -> null
        }

    // Kotlin Char arithmetic wraps at 16 bits, but Char - Char returns a signed Int.
    private fun codeUnit(value: LuaExpression): LuaExpression =
        LuaBinaryOperation(MOD, value, LuaIntegerLiteral(1L shl Char.SIZE_BITS))

    fun toFloatingPoint(value: LuaExpression): LuaExpression =
        if (target == LuaTarget.LUA_5_3) LuaBinaryOperation(MUL, value, LuaNumberLiteral(1.0)) else value

    fun translate(call: IrCall, arguments: List<LuaExpression>): LuaExpression? {
        val symbol = call.symbol
        comparisons[symbol]?.let { return LuaBinaryOperation(it, arguments[0], arguments[1]) }
        if (symbol == symbols.charCode) return arguments.single()
        when (symbols.charOperators[symbol]) {
            OperatorNameConventions.TO_INT, OperatorNameConventions.TO_CHAR, OperatorNameConventions.HASH_CODE -> return arguments.single()
            OperatorNameConventions.TO_BYTE -> return normalizeInt(arguments.single(), Byte.SIZE_BITS)
            OperatorNameConventions.TO_SHORT -> return normalizeInt(arguments.single(), Short.SIZE_BITS)
            OperatorNameConventions.INC -> return codeUnit(LuaBinaryOperation(ADD, arguments.single(), LuaIntegerLiteral(1)))
            OperatorNameConventions.DEC -> return codeUnit(LuaBinaryOperation(SUB, arguments.single(), LuaIntegerLiteral(1)))
            OperatorNameConventions.PLUS -> return codeUnit(LuaBinaryOperation(ADD, arguments[0], arguments[1]))
            OperatorNameConventions.MINUS -> {
                val difference = LuaBinaryOperation(SUB, arguments[0], arguments[1])
                return if (call.type.classOrNull == symbols.builtIns.charClass) codeUnit(difference) else difference
            }
        }
        if (symbol in symbols.toFloatingPoint) return toFloatingPoint(arguments.single())
        symbols.integerConversions[symbol]?.let { [sourceWidth, width] ->
            val value = arguments.single()
            return if (width >= sourceWidth) value else normalizeInt(value, width)
        }
        symbols.floatingOperators[symbol]?.let { operator -> floatingOperation(operator, arguments)?.let { return it } }
        when (symbols.integerOperators[symbol]) {
            OperatorNameConventions.TO_CHAR -> return codeUnit(arguments.single())
            OperatorNameConventions.PLUS -> return normalizeInt(LuaBinaryOperation(ADD, arguments[0], arguments[1]))
            OperatorNameConventions.MINUS -> return normalizeInt(LuaBinaryOperation(SUB, arguments[0], arguments[1]))
            OperatorNameConventions.UNARY_PLUS -> return arguments.single()
            OperatorNameConventions.UNARY_MINUS -> return normalizeInt(LuaUnaryOperation(LuaUnaryOperator.NEGATE, arguments.single()))
            OperatorNameConventions.INC, OperatorNameConventions.DEC -> {
                val op = if (symbols.integerOperators[symbol] == OperatorNameConventions.INC) ADD else SUB
                val width = symbols.integerWidths.getValue(requireNotNull(call.type.classOrNull))
                return normalizeInt(LuaBinaryOperation(op, arguments.single(), LuaIntegerLiteral(1)), width)
            }
        }
        return when (symbol) {
            symbols.builtIns.eqeqeqSymbol -> LuaCall(LuaBuiltIns.rawequal, arguments)
            symbols.builtIns.eqeqSymbol -> {
                if (call.arguments.all { symbols.isSupportedArray(it?.type?.classOrNull) } ||
                    call.arguments.all { it?.type?.classOrNull == symbols.builtIns.unitClass } ||
                    call.arguments.all { it?.type?.classOrNull == symbols.builtIns.nothingClass }
                ) {
                    return LuaCall(LuaBuiltIns.rawequal, arguments)
                }
                val nullCheck = call.arguments.any { it is IrConst && it.value == null }
                val integerEquality = call.arguments.all {
                    it?.type?.classOrNull in symbols.integerWidths
                }
                val stringEquality = call.arguments.all {
                    it?.type?.classOrNull == symbols.builtIns.stringClass
                }
                val booleanEquality = call.arguments.all {
                    it?.type?.classOrNull == symbols.builtIns.booleanClass
                }
                val charEquality = call.arguments.all { it?.type?.classOrNull == symbols.builtIns.charClass }
                if (!nullCheck && !integerEquality && !stringEquality && !booleanEquality && !charEquality) return null
                LuaBinaryOperation(EQ, arguments[0], arguments[1])
            }
            symbols.booleanCompareTo -> {
                // Lua does not order booleans. Map false to 0 and true to 1 without skipping either operand.
                fun ordinal(value: LuaExpression) = LuaBinaryOperation(
                    OR, LuaBinaryOperation(AND, value, LuaIntegerLiteral(1)), LuaIntegerLiteral(0),
                )
                LuaBinaryOperation(SUB, ordinal(arguments[0]), ordinal(arguments[1]))
            }
            symbols.builtIns.booleanNotSymbol -> {
                val operand = arguments.single()
                if (operand is LuaBinaryOperation && operand.operator == EQ) operand.copy(operator = NEQ)
                else LuaUnaryOperation(LuaUnaryOperator.NOT, operand)
            }
            symbols.intInv -> LuaBinaryOperation(SUB, LuaUnaryOperation(LuaUnaryOperator.NEGATE, LuaIntegerLiteral(1)), arguments.single())
            symbols.intShl, symbols.intShr, symbols.intUshr -> shift(symbol, arguments[0], arguments[1])
            else -> null
        }
    }

    // Zero is truthy in both Lua dialects. Compare directly to avoid overflowing subtraction.
    fun compareIntegers(left: LuaName, right: LuaName): LuaExpression {
        val equal = LuaBinaryOperation(AND, LuaBinaryOperation(EQ, left, right), LuaIntegerLiteral(0))
        val minusOne = LuaUnaryOperation(LuaUnaryOperator.NEGATE, LuaIntegerLiteral(1))
        val less = LuaBinaryOperation(AND, LuaBinaryOperation(LT, left, right), minusOne)
        return LuaBinaryOperation(OR, equal, LuaBinaryOperation(OR, less, LuaIntegerLiteral(1)))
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

    private fun bit32(name: String, arguments: List<LuaExpression>): LuaExpression =
        normalizeInt(LuaCall(LuaName(name), arguments, qualifier = LuaName("bit32")))

    fun bitwise(symbol: IrSimpleFunctionSymbol, left: LuaName, right: LuaName, runtime: LuaRuntime): LuaExpression {
        val arguments = listOf(left, right)
        if (target == LuaTarget.LUAU) {
            val operation = when (symbol) {
                symbols.builtIns.intAndSymbol -> "band"
                symbols.intOr -> "bor"
                else -> "bxor"
            }
            return bit32(operation, arguments)
        }
        // a + b = (a xor b) + 2 * (a and b), modulo 2^32.
        val common = LuaCall(runtime.bitAnd, arguments)
        val sum = LuaBinaryOperation(ADD, left, right)
        return normalizeInt(when (symbol) {
            symbols.builtIns.intAndSymbol -> common
            symbols.intOr -> LuaBinaryOperation(SUB, sum, common)
            else -> LuaBinaryOperation(SUB, sum, LuaBinaryOperation(MUL, LuaIntegerLiteral(2), common))
        })
    }

    fun shift(symbol: IrSimpleFunctionSymbol, value: LuaExpression, count: LuaExpression): LuaExpression {
        val distance = LuaBinaryOperation(MOD, count, LuaIntegerLiteral(32))
        if (target == LuaTarget.LUAU) {
            val operation = when (symbol) {
                symbols.intShl -> "lshift"
                symbols.intShr -> "arshift"
                else -> "rshift"
            }
            return bit32(operation, listOf(value, distance))
        }
        val factor = LuaBinaryOperation(POW, LuaIntegerLiteral(2), distance)
        val modulus = LuaIntegerLiteral(1L shl 32)
        if (symbol == symbols.intShl) {
            // Scaling by a power of two is exact. Discard high bits before adding the signed bias.
            return normalizeInt(LuaBinaryOperation(MOD, LuaBinaryOperation(MUL, value, factor), modulus))
        }
        val unsigned = symbol == symbols.intUshr
        val operand = if (unsigned) LuaBinaryOperation(MOD, value, modulus) else value
        val result = LuaCall(LuaName("floor"), listOf(LuaBinaryOperation(DIV, operand, factor)), qualifier = LuaName("math"))
        return if (unsigned) normalizeInt(result) else result
    }

    // For |k| < 2^22, |k * n| + 2^31 <= 2^53 for every Int n. The product
    // and the bias used by normalizeInt are both exact in binary64.
    fun canMultiplyDirectly(call: IrCall): Boolean = call.arguments.any { argument ->
        if (argument?.type?.classOrNull in listOf(symbols.builtIns.byteClass, symbols.builtIns.shortClass)) return@any true
        val factor = (argument as? IrConst)?.value as? Int ?: return@any false
        val limit = (1 shl 22) - 1
        factor in -limit..limit
    }

    fun directProduct(left: LuaExpression, right: LuaExpression): LuaExpression {
        // Permissive casts can supply integral floats. Force integer arithmetic
        // before multiplication so large operands never lose low bits.
        return normalizeInt(LuaBinaryOperation(MUL, integerSubtype(left), integerSubtype(right)))
    }

    private fun integerSubtype(value: LuaExpression): LuaExpression =
        if (target == LuaTarget.LUA_5_3) LuaCall(LuaName("tointeger"), listOf(value), qualifier = LuaName("math")) else value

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
    fun normalizeInt(value: LuaExpression, width: Int = 32): LuaExpression {
        val bias = LuaIntegerLiteral(1L shl (width - 1))
        val shifted = LuaBinaryOperation(ADD, value, bias)
        val normalized = LuaBinaryOperation(SUB, LuaBinaryOperation(MOD, shifted, LuaIntegerLiteral(1L shl width)), bias)
        // The modulus is a float on Lua builds with 32-bit integers. Restore
        // the integer subtype after reducing the result to a signed Kotlin Int.
        return integerSubtype(normalized)
    }
}
