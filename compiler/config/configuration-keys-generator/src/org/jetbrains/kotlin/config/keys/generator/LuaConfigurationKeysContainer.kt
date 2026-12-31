/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.config.keys.generator

import org.jetbrains.kotlin.config.keys.generator.model.KeysContainer
import org.jetbrains.kotlin.lua.config.LuaTarget

@Suppress("unused")
object LuaConfigurationKeysContainer : KeysContainer("org.jetbrains.kotlin.lua.config", "LuaConfigurationKeys") {
    val LUA_TARGET by key<LuaTarget>("Lua output dialect")
    val DCE by key<Boolean>()
    val LUA_ENABLE_ARRAY_RANGE_CHECKS by key<Boolean>()
    val INTEGER_DIVISION_CHECK by key<Boolean>()
    val LUA_INTEGER_WIDTH by key<Int>()
    val LUA_LONG_AS_NUMBER by key<Boolean>()
    val LUA_STRONG_NUMBER_CHECK by key<Boolean>()
    val INCLUDES by key<String>("Main Kotlin/Lua KLIB to link")
    val OUTPUT_FILE by key<String>("Lua script output path")
    val LIBRARIES by key<List<String>>()
    val FRIEND_LIBRARIES by key<List<String>>()
}
