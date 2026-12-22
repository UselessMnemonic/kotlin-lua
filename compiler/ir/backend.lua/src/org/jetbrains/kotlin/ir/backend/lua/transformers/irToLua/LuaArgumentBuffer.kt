/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.transformers.irToLua

import org.jetbrains.kotlin.ir.backend.lua.runtime.LuaBuiltIns
import org.jetbrains.kotlin.lua.ast.*

/**
 * Lua expands only the final argument. For non-final spreads, append each
 * argument group in order and unpack once with an explicit upper bound.
 * select("#", ...) counts holes and trailing nils, including zero results.
 */
internal class LuaArgumentBuffer(freshName: () -> LuaName, private val appendResults: LuaName) {
    private val values = freshName()
    private val size = freshName()

    fun declare(output: MutableList<LuaStatement>) {
        output += LuaLocalVariable(values, LuaEmptyTable)
        output += LuaLocalVariable(size, LuaIntegerLiteral(0))
    }

    fun append(value: LuaExpression): LuaAssignment =
        LuaAssignment(size, LuaCall(appendResults, listOf(values, size, value)))

    fun unpack(): LuaCall = LuaCall(LuaBuiltIns.unpack, listOf(values, LuaIntegerLiteral(1), size))
}
