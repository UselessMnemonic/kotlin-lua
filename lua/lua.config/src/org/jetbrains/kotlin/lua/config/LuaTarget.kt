/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.lua.config

/** Output dialects are independent of host APIs and have no version ordering. */
enum class LuaTarget(val description: String) {
    LUAU("luau"),
    LUA_5_1("5.1");

    companion object {
        fun fromString(value: String): LuaTarget? = entries.firstOrNull { it.description == value }
    }
}
