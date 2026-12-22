/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.runtime

import org.jetbrains.kotlin.lua.ast.*
import org.jetbrains.kotlin.lua.ast.LuaBinaryOperator.ADD
import org.jetbrains.kotlin.lua.ast.LuaBinaryOperator.LE

/** Declare only helpers referenced by this script, in first-use order. */
internal class LuaRuntime {
    private val functions = mutableListOf<LuaLocalFunction>()
    val declarations: List<LuaLocalFunction> get() = functions

    // The buffer belongs to the caller. Nested calls never share values or a cursor.
    val appendResults: LuaName by lazy {
        val name = LuaName("appendResults")
        val values = LuaName("values")
        val size = LuaName("size")
        val index = LuaName("i")
        val count = LuaName("n")
        val one = LuaIntegerLiteral(1)
        fun select(key: LuaExpression) = LuaCall(LuaBuiltIns.select, listOf(key, LuaVararg))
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
            ),
            LuaReturn(size),
        )
        functions += LuaLocalFunction(name, listOf(values, size), body, isVararg = true)
        name
    }
}
