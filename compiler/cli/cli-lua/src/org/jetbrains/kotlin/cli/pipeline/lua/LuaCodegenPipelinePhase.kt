/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.cli.pipeline.lua

import org.jetbrains.kotlin.cli.CliDiagnostics.COMPILER_ARGUMENTS_ERROR
import org.jetbrains.kotlin.cli.pipeline.PerformanceNotifications
import org.jetbrains.kotlin.cli.pipeline.PipelinePhase
import org.jetbrains.kotlin.cli.report
import org.jetbrains.kotlin.ir.backend.lua.transformers.irToLua.LuaCodegenException
import org.jetbrains.kotlin.ir.backend.lua.transformers.irToLua.generateLuaProgram
import org.jetbrains.kotlin.lua.config.dce
import org.jetbrains.kotlin.lua.config.integerDivisionCheck
import org.jetbrains.kotlin.lua.config.luaEnableArrayRangeChecks
import org.jetbrains.kotlin.lua.config.luaIntegerWidth
import org.jetbrains.kotlin.lua.config.luaLongAsNumber
import org.jetbrains.kotlin.lua.config.luaTarget
import org.jetbrains.kotlin.lua.config.outputFile
import org.jetbrains.kotlin.lua.config.luaStrongNumberCheck
import java.io.File

internal object LuaCodegenPipelinePhase : PipelinePhase<LuaLinkedIrPipelineArtifact, LuaBackendPipelineArtifact>(
    name = "LuaCodegenPipelinePhase",
    preActions = setOf(PerformanceNotifications.BackendStarted),
    postActions = setOf(PerformanceNotifications.BackendFinished),
) {
    override fun executePhase(input: LuaLinkedIrPipelineArtifact): LuaBackendPipelineArtifact? {
        val configuration = input.configuration
        val output = configuration.outputFile?.let { File(it).absoluteFile }
        if (output?.isDirectory == true) {
            configuration.report(COMPILER_ARGUMENTS_ERROR, "Lua output is a directory: $output")
            return null
        }
        if (output != null && output.extension !in setOf("lua", "luau")) {
            configuration.report(COMPILER_ARGUMENTS_ERROR, "Expected a .lua or .luau output file: $output")
            return null
        }
        try {
            val program = generateLuaProgram(
                input.mainModule, input.dependencies, input.backendContext.symbols, requireNotNull(configuration.luaTarget), input.appendResults,
                runtimeFunctions = input.runtimeFunctions,
                dce = configuration.dce,
                enableArrayRangeChecks = configuration.luaEnableArrayRangeChecks,
                integerDivisionCheck = configuration.integerDivisionCheck,
                integerWidth = configuration.luaIntegerWidth,
                luaLongAsNumber = configuration.luaLongAsNumber,
                luaStrongNumberCheck = configuration.luaStrongNumberCheck,
            )
            return LuaBackendPipelineArtifact(program, configuration)
        } catch (e: LuaCodegenException) {
            configuration.report(COMPILER_ARGUMENTS_ERROR, e.message!!)
            return null
        }
    }
}
