/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.lua.test

import org.jetbrains.kotlin.lua.config.LuaTarget
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class LuaTestRegistrationTest {
    @Test
    fun lua51(@TempDir directory: File) = testRegistration(LuaTarget.LUA_5_1, directory)

    @Test
    fun lua53(@TempDir directory: File) = testRegistration(LuaTarget.LUA_5_3, directory)

    @Test
    fun luau(@TempDir directory: File) = testRegistration(LuaTarget.LUAU, directory)

    private fun testRegistration(target: LuaTarget, directory: File) {
        val source = directory.resolve("Cases.kt")
        source.writeText(
            """
                package example
                import kotlin.test.AfterTest
                import kotlin.test.BeforeTest
                import kotlin.test.Ignore
                import kotlin.test.Test as Case

                annotation class Test

                @Ignore class Disabled {
                    init { error("must not construct") }
                    @Case fun disabled() { error("ignored suite") }
                }

                class Lifecycle {
                    private var ready = false

                    @BeforeTest fun prepare() {
                        check(!ready)
                        ready = true
                        println("before")
                    }

                    @AfterTest fun cleanup() { println("after") }

                    @Case fun failing() {
                        check(ready)
                        error("deliberate failure ['|]\n")
                    }

                    @Ignore @Case fun ignored() { error("ignored") }

                    @Test fun unrelated() { error("wrong annotation") }

                    @Case fun passing() {
                        check(ready)
                        println("passed")
                    }
                }
            """.trimIndent()
        )
        val klib = directory.resolve("tests.klib")
        compileLuaTestSuite(target, klib, listOf(source))
        assertTrue(source.delete())
        val output = directory.resolve("tests.lua")
        compileLuaTestSuite(target, output, include = klib)
        val lines = runLuaTest(target, output, expectFailure = true)
        val log = lines.joinToString("\n")
        assertEquals(2, lines.count { it.startsWith("##teamcity[testStarted ") }, log)
        assertEquals(2, lines.count { it.startsWith("##teamcity[testFinished ") }, log)
        assertEquals(1, lines.count { it.startsWith("##teamcity[testFailed ") }, log)
        assertTrue(lines.any { it.startsWith("##teamcity[testFailed name='failing'") && "deliberate failure |[|'|||]|n" in it }, log)
        assertTrue("##teamcity[testIgnored name='ignored']" in lines, log)
        assertTrue("##teamcity[testIgnored name='disabled']" in lines, log)
        assertFalse("unrelated" in log, log)
        assertEquals(2, lines.count { it == "before" }, log)
        assertEquals(2, lines.count { it == "after" }, log)
        assertEquals(1, lines.count { it == "passed" }, log)
        assertFalse("OK" in lines, log)

        // Reuse the same linked script. Selection must happen before fixture construction and hooks.
        fun selected(vararg filters: String): List<String> =
            runLuaTest(target, output, arguments = filters.toList()).filter {
                it == "before" || it == "after" || it == "passed" || it.startsWith("##teamcity[testIgnored ")
            }

        val onlyPassing = listOf("before", "passed", "after")
        assertEquals(onlyPassing, selected("--include=example.Lifecycle.passing"))
        assertEquals(onlyPassing, selected("--include=Lifecycle", "--exclude=*fail*", "--exclude=*.ignored"))
        assertEquals(onlyPassing, selected("--include=NoSuchSuite", "--include=*cycle.p*"))
        assertEquals(emptyList<String>(), selected("--include=Lifecycle.passing", "--exclude=example.*"))
        assertEquals(listOf("##teamcity[testIgnored name='disabled']"), selected("--include=Disabled"))
    }

    @Test
    fun explicitMainTakesPrecedence(@TempDir directory: File) {
        val source = directory.resolve("Main.kt")
        source.writeText(
            """
                class Suite {
                    @kotlin.test.Test fun shouldNotRun() { error("unexpected test") }
                }
                fun main() = println("OK")
            """.trimIndent()
        )
        val output = directory.resolve("main.lua")
        compileLuaTestSuite(LuaTarget.LUA_5_1, output, listOf(source))
        assertEquals(listOf("OK"), runLuaTest(LuaTarget.LUA_5_1, output))
    }
}
