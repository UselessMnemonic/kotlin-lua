/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.transformers.irToLua

import org.jetbrains.kotlin.lua.ast.*
import org.jetbrains.kotlin.lua.ast.LuaBinaryOperator.*

/** KL-022. Adapt typed 64-bit integers to the shared two-word KLong layout without floating point. */
internal class LuaLongStorage(factory: LuaName, lowKey: LuaExpression, highKey: LuaExpression) {
    val box = LuaName("boxLong")
    val unbox = LuaName("unboxLong")
    private val value = LuaName("value")

    private fun conversion(name: LuaName, result: LuaExpression): LuaLocalFunction {
        val nullable = LuaBinaryOperation(AND, value, result)
        return LuaLocalFunction(name, listOf(value), LuaBlock(emptyList(), LuaReturn(nullable)))
    }

    val declarations: List<LuaLocalFunction> = listOf(
        conversion(box, LuaCall(factory, listOf(
            LuaBinaryOperation(SUB, LuaBinaryOperation(MOD, LuaBinaryOperation(ADD, value, bias), word), bias),
            LuaBinaryOperation(FLOOR_DIV, value, word),
        ))),
        conversion(unbox, combine(LuaIndex(value, highKey), LuaBinaryOperation(MOD, LuaIndex(value, lowKey), word))),
    )

    companion object {
        private val bias = LuaIntegerLiteral(1L shl 31)
        private val word = LuaIntegerLiteral(1L shl 32)

        private fun combine(high: LuaExpression, low: LuaExpression): LuaExpression =
            LuaBinaryOperation(ADD, LuaBinaryOperation(MUL, high, word), low)

        fun constant(value: Long, integer: (Int) -> LuaExpression): LuaExpression =
            if (value == value.toInt().toLong()) integer(value.toInt())
            else combine(integer((value shr 32).toInt()), LuaIntegerLiteral(value and 0xffffffffL))
    }
}
