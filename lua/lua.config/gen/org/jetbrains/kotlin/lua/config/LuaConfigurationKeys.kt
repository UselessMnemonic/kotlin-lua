/*
 * Copyright 2010-2024 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

@file:Suppress("IncorrectFormatting", "unused")

package org.jetbrains.kotlin.lua.config

/*
 * This file was generated automatically
 * DO NOT MODIFY IT MANUALLY
 */

import org.jetbrains.kotlin.config.CompilerConfiguration
import org.jetbrains.kotlin.config.CompilerConfigurationKey

object LuaConfigurationKeys {
    // Lua output dialect
    @JvmField
    val LUA_TARGET = CompilerConfigurationKey.create<LuaTarget>("LUA_TARGET")

    @JvmField
    val DCE = CompilerConfigurationKey.create<Boolean>("DCE")

    @JvmField
    val LUA_ENABLE_ARRAY_RANGE_CHECKS = CompilerConfigurationKey.create<Boolean>("LUA_ENABLE_ARRAY_RANGE_CHECKS")

    @JvmField
    val INTEGER_DIVISION_CHECK = CompilerConfigurationKey.create<Boolean>("INTEGER_DIVISION_CHECK")

    @JvmField
    val LUA_INTEGER_WIDTH = CompilerConfigurationKey.create<Int>("LUA_INTEGER_WIDTH")

    @JvmField
    val LUA_LONG_AS_NUMBER = CompilerConfigurationKey.create<Boolean>("LUA_LONG_AS_NUMBER")

    @JvmField
    val LUA_STRONG_NUMBER_CHECK = CompilerConfigurationKey.create<Boolean>("LUA_STRONG_NUMBER_CHECK")

    // Main Kotlin/Lua KLIB to link
    @JvmField
    val INCLUDES = CompilerConfigurationKey.create<String>("INCLUDES")

    // Lua script output path
    @JvmField
    val OUTPUT_FILE = CompilerConfigurationKey.create<String>("OUTPUT_FILE")

    @JvmField
    val LIBRARIES = CompilerConfigurationKey.create<List<String>>("LIBRARIES")

    @JvmField
    val FRIEND_LIBRARIES = CompilerConfigurationKey.create<List<String>>("FRIEND_LIBRARIES")

}

var CompilerConfiguration.luaTarget: LuaTarget?
    get() = get(LuaConfigurationKeys.LUA_TARGET)
    set(value) { put(LuaConfigurationKeys.LUA_TARGET, requireNotNull(value) { "nullable values are not allowed" }) }

var CompilerConfiguration.dce: Boolean
    get() = getBoolean(LuaConfigurationKeys.DCE)
    set(value) { put(LuaConfigurationKeys.DCE, value) }

var CompilerConfiguration.luaEnableArrayRangeChecks: Boolean
    get() = getBoolean(LuaConfigurationKeys.LUA_ENABLE_ARRAY_RANGE_CHECKS)
    set(value) { put(LuaConfigurationKeys.LUA_ENABLE_ARRAY_RANGE_CHECKS, value) }

var CompilerConfiguration.integerDivisionCheck: Boolean
    get() = getBoolean(LuaConfigurationKeys.INTEGER_DIVISION_CHECK)
    set(value) { put(LuaConfigurationKeys.INTEGER_DIVISION_CHECK, value) }

var CompilerConfiguration.luaIntegerWidth: Int?
    get() = get(LuaConfigurationKeys.LUA_INTEGER_WIDTH)
    set(value) { put(LuaConfigurationKeys.LUA_INTEGER_WIDTH, requireNotNull(value) { "nullable values are not allowed" }) }

var CompilerConfiguration.luaLongAsNumber: Boolean
    get() = getBoolean(LuaConfigurationKeys.LUA_LONG_AS_NUMBER)
    set(value) { put(LuaConfigurationKeys.LUA_LONG_AS_NUMBER, value) }

var CompilerConfiguration.luaStrongNumberCheck: Boolean
    get() = getBoolean(LuaConfigurationKeys.LUA_STRONG_NUMBER_CHECK)
    set(value) { put(LuaConfigurationKeys.LUA_STRONG_NUMBER_CHECK, value) }

var CompilerConfiguration.includes: String?
    get() = get(LuaConfigurationKeys.INCLUDES)
    set(value) { put(LuaConfigurationKeys.INCLUDES, requireNotNull(value) { "nullable values are not allowed" }) }

var CompilerConfiguration.outputFile: String?
    get() = get(LuaConfigurationKeys.OUTPUT_FILE)
    set(value) { put(LuaConfigurationKeys.OUTPUT_FILE, requireNotNull(value) { "nullable values are not allowed" }) }

var CompilerConfiguration.libraries: List<String>
    get() = getList(LuaConfigurationKeys.LIBRARIES)
    set(value) { put(LuaConfigurationKeys.LIBRARIES, value) }

var CompilerConfiguration.friendLibraries: List<String>
    get() = getList(LuaConfigurationKeys.FRIEND_LIBRARIES)
    set(value) { put(LuaConfigurationKeys.FRIEND_LIBRARIES, value) }

