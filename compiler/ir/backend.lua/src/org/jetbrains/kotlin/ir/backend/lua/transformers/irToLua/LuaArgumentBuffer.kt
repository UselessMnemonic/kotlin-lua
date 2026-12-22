/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.transformers.irToLua

import org.jetbrains.kotlin.lua.ast.*
import org.jetbrains.kotlin.lua.ast.LuaBinaryOperator.ADD
import org.jetbrains.kotlin.lua.ast.LuaBinaryOperator.LE

/**
 * Lua expands only the final argument. For non-final spreads, append each
 * argument group in order and unpack once with an explicit upper bound.
 * select("#", ...) counts holes and trailing nils, including zero results.
 */
internal class LuaArgumentBuffer(freshName: () -> LuaName) {
    private val values = freshName()
    private val size = freshName()
    private val append = freshName()

    fun declare(output: MutableList<LuaStatement>) {
        output += LuaLocalVariable(values, LuaEmptyTable)
        output += LuaLocalVariable(size, LuaIntegerLiteral(0))
        val index = LuaName("i")
        val count = LuaName("n")
        val one = LuaIntegerLiteral(1)
        fun select(key: LuaExpression) = LuaCall(LuaName("select"), listOf(key, LuaVararg))
        val loop = LuaBlock(
            listOf(
                LuaAssignment(size, LuaBinaryOperation(ADD, size, one)),
                LuaIndexAssignment(LuaIndex(values, size), select(index)),
                LuaAssignment(index, LuaBinaryOperation(ADD, index, one)),
            )
        )
        val body = LuaBlock(
            listOf(
                LuaLocalVariable(count, select(LuaStringLiteral("#".encodeToByteArray()))),
                LuaLocalVariable(index, one),
                LuaWhile(LuaBinaryOperation(LE, index, count), loop),
            )
        )
        output += LuaLocalFunction(append, emptyList(), body, isVararg = true)
    }

    fun append(value: LuaExpression): LuaCallStatement = LuaCallStatement(LuaCall(append, listOf(value)))

    fun unpack(): LuaCall = LuaCall(LuaName("unpack"), listOf(values, LuaIntegerLiteral(1), size))
}
