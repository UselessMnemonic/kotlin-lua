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
import org.jetbrains.kotlin.ir.backend.lua.transformers.irToLua.LuaProgram
import org.jetbrains.kotlin.ir.backend.lua.transformers.irToLua.generateLuaProgram
import org.jetbrains.kotlin.js.config.JsGenerationGranularity
import org.jetbrains.kotlin.lua.config.dce
import org.jetbrains.kotlin.lua.config.integerDivisionCheck
import org.jetbrains.kotlin.lua.config.luaEnableArrayRangeChecks
import org.jetbrains.kotlin.lua.config.luaIntegerWidth
import org.jetbrains.kotlin.lua.config.luaLongAsNumber
import org.jetbrains.kotlin.lua.config.luaTarget
import org.jetbrains.kotlin.lua.config.outputFile
import org.jetbrains.kotlin.lua.config.luaStrongNumberCheck
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

internal class LuaCodegenPipelinePhase(
    private val consumeProgram: ((LuaProgram) -> Unit)? = null,
) : PipelinePhase<LuaLinkedIrPipelineArtifact, LuaLinkedIrPipelineArtifact>(
    name = "LuaCodegenPipelinePhase",
    preActions = setOf(PerformanceNotifications.BackendStarted),
    postActions = setOf(PerformanceNotifications.BackendFinished),
) {
    override fun executePhase(input: LuaLinkedIrPipelineArtifact): LuaLinkedIrPipelineArtifact? {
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
            if (output == null) {
                requireNotNull(consumeProgram)(program)
                return input
            }
            val script = program.generate(JsGenerationGranularity.WHOLE_PROGRAM).single().code
            val directory = Files.createDirectories(output.parentFile.toPath())
            val temporary = Files.createTempFile(directory, ".kotlinc-lua-", ".tmp")
            try {
                temporary.toFile().writeText(script)
                Files.move(temporary, output.toPath(), StandardCopyOption.REPLACE_EXISTING)
            } finally {
                Files.deleteIfExists(temporary)
            }
        } catch (e: LuaCodegenException) {
            configuration.report(COMPILER_ARGUMENTS_ERROR, e.message!!)
            return null
        } catch (e: IOException) {
            configuration.report(COMPILER_ARGUMENTS_ERROR, "Cannot write Lua script $output: ${e.message}")
            return null
        }
        return input
    }
}
