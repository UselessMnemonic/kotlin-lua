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
    fun genericForPreservesIteratorTripleAndFalseControl(@TempDir directory: File) {
        val names = listOf(LuaName("key"), LuaName("_"), LuaName("value"))
        val body = LuaBlock(listOf(LuaCallStatement(LuaCall(LuaName("print"), listOf(names.first(), names.last())))))
        val loop = LuaGenericFor(names, LuaCall(LuaName("records"), emptyList()), body)
        for (target in LuaTarget.entries) {
            val file = directory.resolve("iterator.lua")
            file.writeText("""
                local calls = 0
                local function step(state, control)
                    assert(state == "state")
                    if control == 0 then return false, nil, "first" end
                    if control == false then return 1, nil, "second" end
                    return nil, nil, "stop"
                end
                local function records()
                    calls = calls + 1
                    return step, "state", 0
                end
            """.trimIndent() + "\n" + LuaPrinter(target).print(LuaBlock(listOf(loop))) + "assert(calls == 1)\n")
            val tool = if (target == LuaTarget.LUAU) "luau" else "lua${target.description}"
            assertEquals(listOf("false", "first", "1", "second"), runTool(tool, file.path).split(Regex("\\s+")))
        }
    }

    @Test
    fun wideFunctionsPreserveArgumentsAndCapturedLocals(@TempDir directory: File) {
        val parameters = List(201) { LuaName("p$it") }
        val locals = List(201) { LuaName("v$it") }
        val read = LuaName("read")
        val inner = LuaBlock(
            locals.map { LuaLocalVariable(it, parameters.last()) },
            LuaReturn(LuaCall(LuaName("print"), listOf(parameters.first(), parameters[1], locals.last(), LuaVararg))),
        )
        val outer = LuaBlock(listOf(LuaLocalFunction(read, emptyList(), inner, isVararg = true)), LuaReturn(read))
        val program = LuaBlock(listOf(LuaLocalFunction(LuaName("capture"), parameters, outer)))
        val arguments = List(201) { if (it == 1) "nil" else it.toString() }.joinToString()
        for (target in LuaTarget.entries) {
            val file = directory.resolve("wide.lua")
            file.writeText(LuaPrinter(target).print(program) + "capture($arguments)(false, nil)\n")
            val tool = if (target == LuaTarget.LUAU) "luau" else "lua${target.description}"
            assertEquals(listOf("0", "nil", "200", "false", "nil"), runTool(tool, file.path).split(Regex("\\s+")))
        }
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
                if (target != LuaTarget.LUA_5_1) {
                    val division = LuaBinaryOperation(LuaBinaryOperator.FLOOR_DIV, LuaIntegerLiteral(7), LuaIntegerLiteral(2))
                    appendLine("assert(" + printer.print(division) + " == 3)")
                }
            })
            when (target) {
                LuaTarget.LUA_5_1 -> {
                    runTool("luac5.1", "-p", file.path)
                    assertEquals("7", runTool("lua5.1", file.path))
                }
                LuaTarget.LUA_5_3 -> assertEquals("7", runTool("lua5.3", file.path))
                LuaTarget.LUAU -> {
                    runTool("luau-compile", "--null", file.path)
                    assertEquals("7", runTool("luau", file.path))
                }
            }
        }
    }
}
