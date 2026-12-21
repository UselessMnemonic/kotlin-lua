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
    val LIBRARIES = CompilerConfigurationKey.create<List<String>>("LIBRARIES")

}

var CompilerConfiguration.luaTarget: LuaTarget?
    get() = get(LuaConfigurationKeys.LUA_TARGET)
    set(value) { put(LuaConfigurationKeys.LUA_TARGET, requireNotNull(value) { "nullable values are not allowed" }) }

var CompilerConfiguration.libraries: List<String>
    get() = getList(LuaConfigurationKeys.LIBRARIES)
    set(value) { put(LuaConfigurationKeys.LIBRARIES, value) }

