/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.transformers.irToLua

import org.jetbrains.kotlin.lua.ast.LuaCall
import org.jetbrains.kotlin.lua.ast.LuaName

internal interface LuaCoroutineHelpers {
    fun frame(resume: LuaName): LuaCall
    fun suspended(): LuaCall
    fun result(value: LuaName): LuaCall
    fun start(frame: LuaName, resume: LuaName): LuaCall
    fun unit(): LuaCall
}
