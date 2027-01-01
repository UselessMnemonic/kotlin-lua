/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.buildtools.tests.compilation

import org.jetbrains.kotlin.buildtools.api.CompilationResult
import org.jetbrains.kotlin.buildtools.api.arguments.ExperimentalCompilerArgument
import org.jetbrains.kotlin.buildtools.api.arguments.LuaCompilerArguments.Companion.LIBRARIES
import org.jetbrains.kotlin.buildtools.api.arguments.LuaCompilerArguments.Companion.LUA_TARGET
import org.jetbrains.kotlin.buildtools.api.arguments.LuaCompilerLinkingArguments.Companion.X_IR_DCE
import org.jetbrains.kotlin.buildtools.api.lua.LuaPlatformToolchain.Companion.lua
import org.jetbrains.kotlin.buildtools.api.lua.luaKlibCompilationOperation
import org.jetbrains.kotlin.buildtools.api.lua.luaLinkingOperation
import org.jetbrains.kotlin.buildtools.tests.CompilerExecutionStrategyConfiguration
import org.jetbrains.kotlin.buildtools.tests.compilation.model.BtaV2StrategyAgnosticCompilationTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import java.io.File
import kotlin.io.path.fileSize
import kotlin.io.path.writeText

@OptIn(ExperimentalCompilerArgument::class)
class LuaBuildSessionTest : BaseCompilationTest() {
    @BtaV2StrategyAgnosticCompilationTest
    fun compileAndLinkBothDialectsInOneSession(strategy: CompilerExecutionStrategyConfiguration) {
        val [toolchains, policy] = strategy
        val source = workingDirectory.resolve("main.kt")
        source.writeText("""fun main() { println("OK") }""")
        toolchains.createBuildSession().use { session ->
            for ([platform, dialect] in listOf("lua" to "5.1", "luau" to "luau")) {
                val libraries = System.getProperty("kotlin.build-tools-api.test.${platform}StdlibClasspath")
                    .split(File.pathSeparator).map { File(it).toPath() }
                val klib = workingDirectory.resolve("$platform.klib")
                val script = workingDirectory.resolve("main.$platform")
                val compile = toolchains.lua.luaKlibCompilationOperation(listOf(source), klib) {
                    compilerArguments[LUA_TARGET] = dialect
                    compilerArguments[LIBRARIES] = libraries
                }
                assertEquals(CompilationResult.COMPILATION_SUCCESS, session.executeOperation(compile, policy))
                assertTrue(klib.fileSize() > 0)

                val link = toolchains.lua.luaLinkingOperation(klib, script) {
                    compilerArguments[LUA_TARGET] = dialect
                    compilerArguments[LIBRARIES] = libraries
                    compilerArguments[X_IR_DCE] = true
                }
                assertEquals(CompilationResult.COMPILATION_SUCCESS, session.executeOperation(link, policy))
                assertTrue(script.fileSize() > 0)
            }
        }
    }
}
