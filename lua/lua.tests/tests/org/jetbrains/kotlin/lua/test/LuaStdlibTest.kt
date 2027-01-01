/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.lua.test

import org.jetbrains.kotlin.lua.config.LuaTarget
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class LuaStdlibTest {
    private val sources = listOf(
        "collections/IteratorsTest.kt",
        "collections/ListBinarySearchTest.kt",
        "comparisons/BooleanOrderingTest.kt",
        "comparisons/OrderingTest.kt",
        "ranges/CoercionTest.kt",
    ).map { File("libraries/stdlib/test", it) }

    @Test
    fun lua51(@TempDir directory: File) = runLuaStdlibTests(LuaTarget.LUA_5_1, directory, sources)

    @Test
    fun lua53(@TempDir directory: File) = runLuaStdlibTests(LuaTarget.LUA_5_3, directory, sources)

    @Test
    fun luau(@TempDir directory: File) = runLuaStdlibTests(LuaTarget.LUAU, directory, sources)
}
