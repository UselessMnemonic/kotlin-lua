/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.runtime

import org.jetbrains.kotlin.lua.ast.LuaName

/** Native functions available in both target dialects. */
internal object LuaBuiltIns {
    val type = LuaName("type")
    val getmetatable = LuaName("getmetatable")
    val rawget = LuaName("rawget")
    val rawset = LuaName("rawset")
    val print = LuaName("print")
    val require = LuaName("require")
    val error = LuaName("error")
    val pcall = LuaName("pcall")
    val rawequal = LuaName("rawequal")
    val setmetatable = LuaName("setmetatable")
    val select = LuaName("select")
    val unpack = LuaName("unpack")
}
