/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.lua.test

import org.jetbrains.kotlin.lua.config.LuaTarget
import org.jetbrains.kotlin.test.model.BinaryArtifactHandler
import org.jetbrains.kotlin.test.model.TestModule
import org.jetbrains.kotlin.test.services.TestServices
import org.jetbrains.kotlin.test.services.sourceProviders.AbstractLauncherAdditionalSourceProvider
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import java.io.File
import java.util.concurrent.TimeUnit

internal class LuaLauncherSourceProvider(testServices: TestServices) : AbstractLauncherAdditionalSourceProvider(testServices) {
    override fun generateLauncherContent(boxFqName: String, expectedResult: String): String =
        """
            fun main() {
                val result = $boxFqName()
                if (result != "$expectedResult") {
                    // Lua 5.1 and Luau do not render an uncaught Kotlin exception table.
                    kotlin.io.println("Expected <$expectedResult>, actual <${'$'}result>")
                    throw AssertionError(result)
                }
                kotlin.io.println("OK")
            }
        """.trimIndent()
}

internal class LuaBoxRunner(testServices: TestServices, private val target: LuaTarget) :
    BinaryArtifactHandler<LuaArtifact>(testServices, LuaArtifact.Kind, failureDisablesNextSteps = true, doNotRunIfThereWerePreviousFailures = true) {
    private var executed = false

    override fun processModule(module: TestModule, info: LuaArtifact) {
        if (!info.isExecutable) return
        runLuaTest(target, info.file)
        executed = true
    }

    override fun processAfterAllModules(someAssertionWasFailed: Boolean) {
        if (!someAssertionWasFailed) assertTrue(executed, "No module executed box()")
    }
}

fun runLuaTest(
    target: LuaTarget,
    file: File,
    expectFailure: Boolean = false,
    arguments: List<String> = emptyList(),
    timeoutMinutes: Long = 3,
): List<String> {
    val tool = if (target == LuaTarget.LUAU) "luau" else "lua${target.description}"
    val interpreter = System.getProperty("lua.test.$tool", tool)
    val log = file.resolveSibling("$tool.log")
    val command = buildList {
        add(interpreter)
        add(file.path)
        if (target == LuaTarget.LUAU && arguments.isNotEmpty()) add("-a")
        addAll(arguments)
    }
    val process = ProcessBuilder(command).redirectErrorStream(true).redirectOutput(log).start()
    try {
        assertTrue(process.waitFor(timeoutMinutes, TimeUnit.MINUTES), "$tool timed out running ${file}")
    } finally {
        if (process.isAlive) process.destroyForcibly().waitFor()
    }
    val lines = log.readLines()
    val message = lines.joinToString("\n")
    if (expectFailure) {
        assertTrue(process.exitValue() != 0, message)
    } else {
        assertEquals(0, process.exitValue(), message)
        assertEquals("OK", lines.lastOrNull(), message)
    }
    return lines
}
