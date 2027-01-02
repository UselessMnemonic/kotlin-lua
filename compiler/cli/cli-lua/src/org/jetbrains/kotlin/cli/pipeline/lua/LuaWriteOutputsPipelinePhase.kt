/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.cli.pipeline.lua

import org.jetbrains.kotlin.cli.CliDiagnostics.COMPILER_ARGUMENTS_ERROR
import org.jetbrains.kotlin.cli.pipeline.PipelinePhase
import org.jetbrains.kotlin.cli.report
import org.jetbrains.kotlin.js.config.JsGenerationGranularity
import org.jetbrains.kotlin.lua.config.outputFile
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import kotlin.io.path.writeText

internal object LuaWriteOutputsPipelinePhase : PipelinePhase<LuaBackendPipelineArtifact, LuaBackendPipelineArtifact>(
    name = "LuaWriteOutputsPipelinePhase",
) {
    override fun executePhase(input: LuaBackendPipelineArtifact): LuaBackendPipelineArtifact? {
        val output = File(requireNotNull(input.configuration.outputFile)).absoluteFile
        val script = input.program.generate(JsGenerationGranularity.WHOLE_PROGRAM).single()
        try {
            writeLuaOutput(output) { it.writeText(script.code) }
        } catch (e: IOException) {
            input.configuration.report(COMPILER_ARGUMENTS_ERROR, "Cannot write Lua script $output: ${e.message}")
            return null
        }
        return input
    }
}

/** Keep the previous script or packed KLIB until its replacement has been written successfully. */
internal inline fun writeLuaOutput(output: File, write: (Path) -> Unit) {
    val directory = Files.createDirectories(output.parentFile.toPath())
    val temporary = Files.createTempFile(directory, ".kotlinc-lua-", ".${output.extension}")
    try {
        write(temporary)
        Files.move(temporary, output.toPath(), StandardCopyOption.REPLACE_EXISTING)
    } finally {
        Files.deleteIfExists(temporary)
    }
}
