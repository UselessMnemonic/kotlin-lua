/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.lua.ast

sealed interface LuaExpression

data class LuaIntegerLiteral(val value: Long) : LuaExpression {
    init {
        require(value in 0..(1L shl 53)) { "Expected an exactly representable unsigned integer literal" }
    }
}

data class LuaNumberLiteral(val value: Double) : LuaExpression {
    init {
        require(value.isFinite() && value.toRawBits() >= 0) { "Expected a finite unsigned number literal" }
    }
}

enum class LuaBinaryOperator(val token: String, internal val precedence: Int, internal val rightAssociative: Boolean = false) {
    OR("or", 1), AND("and", 2),
    EQ("==", 3), NEQ("~=", 3), LT("<", 3), LE("<=", 3), GT(">", 3), GE(">=", 3),
    CONCAT("..", 4, true),
    ADD("+", 5), SUB("-", 5),
    MUL("*", 6), DIV("/", 6), MOD("%", 6), FLOOR_DIV("//", 6),
    POW("^", 8, true),
}

data class LuaBinaryOperation(
    val operator: LuaBinaryOperator,
    val left: LuaExpression,
    val right: LuaExpression,
) : LuaExpression

data class LuaName(val identifier: String) : LuaExpression {
    init {
        require(isValid(identifier)) { "Invalid Lua identifier: $identifier" }
    }

    companion object {
        fun isValid(identifier: String): Boolean = identifier.matches(pattern) && identifier !in keywords

        private val pattern = Regex("[a-zA-Z_][a-zA-Z_0-9]*")
        private val keywords = setOf(
            "and", "break", "do", "else", "elseif", "end", "false", "for", "function", "if", "in",
            "local", "nil", "not", "or", "repeat", "return", "then", "true", "until", "while",
        )
    }
}

/** Native Lua bytes. Encoding Kotlin strings is a separate lowering decision. */
class LuaStringLiteral(bytes: ByteArray) : LuaExpression {
    internal val bytes: ByteArray = bytes.copyOf()
}

data class LuaBooleanLiteral(val value: Boolean) : LuaExpression

object LuaNilLiteral : LuaExpression

object LuaEmptyTable : LuaExpression
data class LuaTableLiteral(val elements: List<LuaExpression>) : LuaExpression

object LuaVararg : LuaExpression

enum class LuaUnaryOperator(val token: String) {
    NEGATE("-"), NOT("not"), LENGTH("#"),
}

data class LuaUnaryOperation(val operator: LuaUnaryOperator, val operand: LuaExpression) : LuaExpression

data class LuaIndex(val receiver: LuaName, val key: LuaExpression) : LuaExpression

data class LuaCall(
    val callee: LuaName,
    val arguments: List<LuaExpression>,
    val method: LuaName? = null,
    val qualifier: LuaName? = null,
) : LuaExpression

/** Parentheses force one result even in the final argument or return position. */
data class LuaSingleResult(val call: LuaCall) : LuaExpression
