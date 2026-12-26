/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.runtime

import org.jetbrains.kotlin.lua.ast.*
import org.jetbrains.kotlin.lua.ast.LuaBinaryOperator.AND
import org.jetbrains.kotlin.lua.ast.LuaBinaryOperator.EQ
import org.jetbrains.kotlin.lua.ast.LuaBinaryOperator.NEQ

/** Declare only helpers referenced by this script, in first-use order. */
internal class LuaRuntime {
    private val functions = mutableListOf<LuaLocalFunction>()
    val declarations: List<LuaLocalFunction> get() = functions

    val isInstance: LuaName by lazy {
        val name = LuaName("isInstance")
        val value = LuaName("value")
        val target = LuaName("target")
        val key = LuaName("mtKey")
        val klass = LuaName("class")
        fun isTable(x: LuaName) = LuaBinaryOperation(
            EQ, LuaCall(LuaBuiltIns.type, listOf(x)), LuaStringLiteral("table".encodeToByteArray())
        )

        // Check the protected class before indexing the receiver. Ordinary foreign tables
        // can implement arbitrary __index hooks. Visible class identity alone is insufficient.
        val check = listOf<LuaExpression>(
            isTable(value),
            isTable(klass),
            LuaBinaryOperation(NEQ, LuaCall(LuaBuiltIns.rawget, listOf(klass, key)), LuaNilLiteral),
            LuaBinaryOperation(EQ, LuaIndex(value, target), LuaBooleanLiteral(true)),
        ).reduce { left, right -> LuaBinaryOperation(AND, left, right) }
        val body = LuaBlock(
            listOf(LuaLocalVariable(klass, LuaCall(LuaBuiltIns.getmetatable, listOf(value)))),
            LuaReturn(check),
        )
        functions += LuaLocalFunction(name, listOf(value, target, key), body)
        name
    }
}
