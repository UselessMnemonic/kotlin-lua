/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.cli

import org.jetbrains.kotlin.cli.common.ExitCode
import org.jetbrains.kotlin.cli.lua.K2LuaCompiler
import org.jetbrains.kotlin.cli.pipeline.lua.LuaConfigurationUpdater
import org.jetbrains.kotlin.config.CompilerConfiguration
import org.jetbrains.kotlin.config.targetPlatform
import org.jetbrains.kotlin.lua.config.LuaTarget
import org.jetbrains.kotlin.lua.config.luaTarget
import org.jetbrains.kotlin.platform.lua.LuaPlatforms
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream
import java.io.PrintStream

class LuaCompilerInvocationTest {
    private fun checkInvocation(expected: ExitCode, diagnostic: String, vararg args: String) {
        val output = ByteArrayOutputStream()
        val result = PrintStream(output).use { K2LuaCompiler().exec(it, *args) }
        assertEquals(expected, result, output.toString())
        assertTrue(diagnostic in output.toString(), output.toString())
    }

    @Test
    fun informationalInvocationsNeedNoDialect() {
        checkInvocation(ExitCode.OK, "-lua-target", "-help")
        checkInvocation(ExitCode.OK, "kotlinc-lua", "-version")
    }

    @Test
    fun compilationRequiresAnExplicitSupportedDialect() {
        checkInvocation(ExitCode.COMPILATION_ERROR, "no value passed for argument -lua-target", "-lua-target")
        checkInvocation(ExitCode.COMPILATION_ERROR, "missing required -lua-target", "source.kt")
        checkInvocation(ExitCode.COMPILATION_ERROR, "missing required -lua-target", "-version", "source.kt")
        for (value in listOf("5.4", "5.5", "unknown")) {
            checkInvocation(ExitCode.COMPILATION_ERROR, "unknown Lua target: $value", "-lua-target", value, "source.kt")
        }
    }

    @Test
    fun dialectReachesConfigurationWithoutEnablingCompilation() {
        val compiler = K2LuaCompiler()
        for (target in LuaTarget.entries) {
            val args = compiler.createArguments()
            compiler.parseArguments(arrayOf("-lua-target", target.description, "source.kt"), args)
            val configuration = CompilerConfiguration.create()
            LuaConfigurationUpdater.fillConfiguration(args, configuration)
            assertEquals(LuaPlatforms.defaultLuaPlatform, configuration.targetPlatform)
            assertEquals(target, configuration.luaTarget)
            checkInvocation(ExitCode.COMPILATION_ERROR, "source compilation is not implemented", "-lua-target", target.description, "source.kt")
        }
    }
}
