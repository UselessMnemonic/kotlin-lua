/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.platform

import org.jetbrains.kotlin.analyzer.common.CommonDefaultImportsProvider
import org.jetbrains.kotlin.cli.create
import org.jetbrains.kotlin.config.CompilerConfiguration
import org.jetbrains.kotlin.config.targetPlatform
import org.jetbrains.kotlin.lua.config.LuaTarget
import org.jetbrains.kotlin.lua.config.luaTarget
import org.jetbrains.kotlin.lua.resolve.LuaDefaultImportsProvider
import org.jetbrains.kotlin.platform.js.JsPlatforms
import org.jetbrains.kotlin.platform.jvm.isJvm
import org.jetbrains.kotlin.platform.lua.LuaPlatforms
import org.jetbrains.kotlin.util.PerformanceManagerImpl
import org.jetbrains.kotlin.util.PlatformType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LuaPlatformTest {
    private val lua = LuaPlatforms.defaultLuaPlatform

    @Test
    fun singleLuaPlatform() {
        assertSame(LuaPlatforms.DefaultSimpleLuaPlatform, lua.single())
        assertEquals(lua, CommonPlatforms.allSimplePlatforms.single { it.isLua() })
        assertEquals("Lua", lua.presentableDescription)
        assertEquals("Lua []", lua.single().serializeToString())
        assertFalse(lua.isCommon())
        assertFalse(lua.isJvm())
        assertFalse(lua.isJs())
        assertFalse(lua.isWasm())
        assertFalse(lua.isNative())
        assertEquals(PlatformType.Lua, PerformanceManagerImpl(lua, "Lua").unitStats.platform)
    }

    @Test
    fun metadataUsesCommonImports() {
        assertEquals(CommonDefaultImportsProvider.getDefaultImports(true), LuaDefaultImportsProvider.getDefaultImports(true))
        assertTrue(LuaDefaultImportsProvider.excludedImports.isEmpty())
    }

    @Test
    fun mixedPlatformIsNeitherLuaNorWeb() {
        val mixed = TargetPlatform(lua.componentPlatforms + JsPlatforms.defaultJsPlatform.componentPlatforms)
        assertTrue(mixed.isCommon())
        assertFalse(mixed.isLua())
        assertFalse(mixed.isMultiplatformWeb())
        assertFalse(null.isLua())
    }

    @Test
    fun dialectIsExplicitAndLocalToTheCompilation() {
        val first = CompilerConfiguration.create().apply { targetPlatform = lua }
        val second = CompilerConfiguration.create().apply { targetPlatform = lua }
        assertNull(first.luaTarget)
        first.luaTarget = LuaTarget.LUAU
        second.luaTarget = LuaTarget.LUA_5_1
        assertEquals(lua, first.targetPlatform)
        assertEquals(lua, second.targetPlatform)
        assertEquals(LuaTarget.LUAU, first.luaTarget)
        assertEquals(LuaTarget.LUA_5_1, second.luaTarget)
    }

    @Test
    fun parseOnlyKnownDialects() {
        assertEquals(LuaTarget.LUAU, LuaTarget.fromString("luau"))
        assertEquals(LuaTarget.LUA_5_1, LuaTarget.fromString("5.1"))
        for (value in listOf("", "unknown", "5.4", "5.5", "js")) {
            assertNull(LuaTarget.fromString(value), value)
        }
    }
}
