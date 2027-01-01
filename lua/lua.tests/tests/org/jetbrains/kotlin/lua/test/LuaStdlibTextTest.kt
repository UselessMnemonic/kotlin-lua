/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.lua.test

import org.jetbrains.kotlin.lua.config.LuaTarget
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class LuaStdlibTextTest {
    private val sources = listOf(
        "collections/ComparisonDSL.kt",
        "collections/CollectionBehaviors.kt",
        "text/BytesHexFormatTest.kt",
        "text/CharTest.kt",
        "text/CodePointIterationTest.kt",
        "text/CodePointRangeTest.kt",
        "text/CodePointStringBuilderTest.kt",
        "text/CodePointTest.kt",
        "text/NumberHexFormatTest.kt",
        "text/RegexTest.kt",
        "text/StringBuilderTest.kt",
        "text/StringEncodingTest.kt",
        "text/StringTest.kt",
    ).map { File("libraries/stdlib/test", it) }

    @Test
    fun lua51(@TempDir directory: File) = runTextTests(LuaTarget.LUA_5_1, directory)

    @Test
    fun lua53(@TempDir directory: File) = runTextTests(LuaTarget.LUA_5_3, directory)

    @Test
    fun luau(@TempDir directory: File) = runTextTests(LuaTarget.LUAU, directory)

    private fun runTextTests(target: LuaTarget, directory: File) =
        runLuaStdlibTests(
            target, directory, sources,
            expectedCount = 312,
            stdlibActuals = listOf(File("libraries/stdlib/lua/test/stringEncoding.kt")),
        )
}
