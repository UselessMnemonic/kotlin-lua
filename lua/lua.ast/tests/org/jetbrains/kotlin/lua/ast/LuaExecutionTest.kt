/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.lua.ast

import org.jetbrains.kotlin.lua.config.LuaTarget
import org.junit.jupiter.api.condition.EnabledIfSystemProperty
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

@EnabledIfSystemProperty(named = "lua.test.luau", matches = ".+")
class LuaExecutionTest {
    private fun runTool(name: String, vararg arguments: String): String {
        val executable = requireNotNull(System.getProperty("lua.test.$name"))
        val process = ProcessBuilder(executable, *arguments).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().use { it.readText() }
        assertEquals(0, process.waitFor(), "$name: $output")
        return output.trim()
    }

    @Test
    fun checkAndExecute(@TempDir directory: File) {
        for (target in LuaTarget.entries) {
            val printer = LuaPrinter(target)
            val file = directory.resolve("seating.lua")
            val call = LuaCall(LuaName("pair"), emptyList())
            val bytes = LuaStringLiteral(ByteArray(256) { it.toByte() })
            file.writeText(buildString {
                append(printer.print(seatingProgram()))
                appendLine("local bytes = " + printer.print(bytes))
                appendLine("assert(#bytes == 256)")
                appendLine("for i = 1, 256 do assert(string.byte(bytes, i) == i - 1) end")
                appendLine("local function pair() return 1, 2 end")
                appendLine("assert(select('#', " + printer.print(call) + ") == 2)")
                appendLine("assert(select('#', " + printer.print(LuaSingleResult(call)) + ") == 1)")
                if (target == LuaTarget.LUAU) {
                    val division = LuaBinaryOperation(LuaBinaryOperator.FLOOR_DIV, LuaIntegerLiteral(7), LuaIntegerLiteral(2))
                    appendLine("assert(" + printer.print(division) + " == 3)")
                }
            })
            when (target) {
                LuaTarget.LUA_5_1 -> {
                    runTool("luac5.1", "-p", file.path)
                    assertEquals("7", runTool("lua5.1", file.path))
                }
                LuaTarget.LUAU -> {
                    runTool("luau-compile", "--null", file.path)
                    assertEquals("7", runTool("luau", file.path))
                }
            }
        }
    }
}
