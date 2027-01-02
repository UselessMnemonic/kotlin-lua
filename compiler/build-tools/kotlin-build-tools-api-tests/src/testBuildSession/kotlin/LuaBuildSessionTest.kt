/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.buildtools.tests.compilation

import org.jetbrains.kotlin.buildtools.api.BaseCompilationOperation
import org.jetbrains.kotlin.buildtools.api.CompilationResult
import org.jetbrains.kotlin.buildtools.api.SourcesChanges
import org.jetbrains.kotlin.buildtools.api.arguments.ExperimentalCompilerArgument
import org.jetbrains.kotlin.buildtools.api.arguments.LuaCompilerArguments.Companion.LIBRARIES
import org.jetbrains.kotlin.buildtools.api.arguments.LuaCompilerArguments.Companion.LUA_TARGET
import org.jetbrains.kotlin.buildtools.api.arguments.LuaCompilerKlibArguments.Companion.X_KLIB_RELATIVE_PATH_BASE
import org.jetbrains.kotlin.buildtools.api.arguments.LuaCompilerLinkingArguments.Companion.X_IR_DCE
import org.jetbrains.kotlin.buildtools.api.lua.LuaPlatformToolchain.Companion.lua
import org.jetbrains.kotlin.buildtools.api.lua.luaKlibCompilationOperation
import org.jetbrains.kotlin.buildtools.api.lua.luaLinkingOperation
import org.jetbrains.kotlin.buildtools.api.lua.operations.LuaKlibCompilationOperation.Companion.INCREMENTAL_COMPILATION
import org.jetbrains.kotlin.buildtools.api.lua.operations.historyBasedIcConfiguration
import org.jetbrains.kotlin.buildtools.api.trackers.CompilerLookupTracker
import org.jetbrains.kotlin.buildtools.tests.CompilerExecutionStrategyConfiguration
import org.jetbrains.kotlin.buildtools.tests.compilation.model.BtaV2StrategyAgnosticCompilationTest
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import java.io.File
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.fileSize
import kotlin.io.path.readBytes
import kotlin.io.path.writeText

@OptIn(ExperimentalCompilerArgument::class)
class LuaBuildSessionTest : BaseCompilationTest() {
    @BtaV2StrategyAgnosticCompilationTest
    fun compileAndLinkBothDialectsInOneSession(strategy: CompilerExecutionStrategyConfiguration) {
        val [toolchains, policy] = strategy
        toolchains.createBuildSession().use { session ->
            for ([platform, dialect] in listOf("lua" to "5.1", "luau" to "luau")) {
                val libraries = System.getProperty("kotlin.build-tools-api.test.${platform}StdlibClasspath")
                    .split(File.pathSeparator).map { File(it).toPath() }
                fun compile(directory: Path): Path {
                    directory.createDirectories()
                    val source = directory.resolve("main.kt")
                    source.writeText("""fun main() { println("OK") }""")
                    val klib = directory.resolve("$platform.klib")
                    val operation = toolchains.lua.luaKlibCompilationOperation(listOf(source), klib) {
                        compilerArguments[LUA_TARGET] = dialect
                        compilerArguments[LIBRARIES] = libraries
                        compilerArguments[X_KLIB_RELATIVE_PATH_BASE] = listOf(directory)
                    }
                    assertEquals(CompilationResult.COMPILATION_SUCCESS, session.executeOperation(operation, policy))
                    return klib
                }

                val klib = compile(workingDirectory.resolve("original"))
                val relocated = compile(workingDirectory.resolve("second checkout"))
                assertArrayEquals(klib.readBytes(), relocated.readBytes())

                val script = workingDirectory.resolve("main.$platform")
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

    @BtaV2StrategyAgnosticCompilationTest
    fun rebuildPackedKlib(strategy: CompilerExecutionStrategyConfiguration) {
        val [toolchains, policy] = strategy
        toolchains.createBuildSession().use { session ->
            for ([platform, dialect] in listOf("lua" to "5.1", "lua" to "5.3", "luau" to "luau")) {
                val libraries = System.getProperty("kotlin.build-tools-api.test.${platform}StdlibClasspath")
                    .split(File.pathSeparator).map { File(it).toPath() }
                val directory = workingDirectory.resolve(dialect).createDirectories()
                val main = directory.resolve("Main.kt").apply { writeText("fun main() = println(value())") }
                val library = directory.resolve("Library.kt").apply { writeText("internal fun value(): Int = 1") }
                val klib = directory.resolve("application.klib")
                val cache = directory.resolve("cache")

                fun compile(vararg expectedSources: Path) {
                    val lookups = mutableSetOf<Path>()
                    val operation = toolchains.lua.luaKlibCompilationOperation(listOf(main, library), klib) {
                        compilerArguments[LUA_TARGET] = dialect
                        compilerArguments[LIBRARIES] = libraries
                        this[BaseCompilationOperation.LOOKUP_TRACKER] = object : CompilerLookupTracker {
                            override fun recordLookup(filePath: String, scopeFqName: String, scopeKind: CompilerLookupTracker.ScopeKind, name: String) {
                                lookups.add(File(filePath).toPath())
                            }

                            override fun clear() = lookups.clear()
                        }
                        this[INCREMENTAL_COMPILATION] = historyBasedIcConfiguration(
                            directory, cache, SourcesChanges.ToBeCalculated, emptyList()
                        )
                    }
                    assertEquals(CompilationResult.COMPILATION_SUCCESS, session.executeOperation(operation, policy))
                    assertEquals(expectedSources.toSet(), lookups)
                    assertTrue(main.toFile().isFile)
                }

                compile(main, library)
                val original = klib.readBytes()
                library.writeText("internal fun value(): Int = 42")
                compile(library)
                assertFalse(original.contentEquals(klib.readBytes()))
                val script = directory.resolve("main.lua")
                val link = toolchains.lua.luaLinkingOperation(klib, script) {
                    compilerArguments[LUA_TARGET] = dialect
                    compilerArguments[LIBRARIES] = libraries
                }
                assertEquals(CompilationResult.COMPILATION_SUCCESS, session.executeOperation(link, policy))
                assertTrue(script.fileSize() > 0)
            }
        }
    }
}
