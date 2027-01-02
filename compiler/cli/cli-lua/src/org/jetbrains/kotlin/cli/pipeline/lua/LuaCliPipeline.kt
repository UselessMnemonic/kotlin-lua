/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.cli.pipeline.lua

import org.jetbrains.kotlin.backend.common.phaser.then
import org.jetbrains.kotlin.cli.common.arguments.K2LuaCompilerArguments
import org.jetbrains.kotlin.cli.pipeline.AbstractCliPipeline
import org.jetbrains.kotlin.cli.pipeline.ArgumentsPipelineArtifact
import org.jetbrains.kotlin.cli.pipeline.FrontendFilesForPluginsGenerationPipelinePhase
import org.jetbrains.kotlin.cli.pipeline.PipelineContext
import org.jetbrains.kotlin.config.phaser.CompilerPhase
import org.jetbrains.kotlin.ir.backend.lua.transformers.irToLua.LuaProgram
import org.jetbrains.kotlin.util.PerformanceManager

class LuaCliPipeline @JvmOverloads constructor(
    override val defaultPerformanceManager: PerformanceManager,
    private val consumeProgram: ((LuaProgram) -> Unit)? = null,
) : AbstractCliPipeline<K2LuaCompilerArguments>() {
    override fun createCompoundPhase(arguments: K2LuaCompilerArguments): CompilerPhase<PipelineContext, ArgumentsPipelineArtifact<K2LuaCompilerArguments>, *> {
        if (arguments.version && arguments.freeArgs.isEmpty() && arguments.includes == null) return LuaConfigurationPipelinePhase
        val fir2Ir = LuaConfigurationPipelinePhase then
                LuaFrontendPipelinePhase then
                FrontendFilesForPluginsGenerationPipelinePhase() then
                LuaFir2IrPipelinePhase
        if (arguments.outputFile?.endsWith(".klib") == true) return fir2Ir then LuaKlibSerializationPipelinePhase
        val lowering = fir2Ir then LuaIrLinkingPipelinePhase then LuaIrLoweringPipelinePhase
        if (arguments.outputFile != null) return lowering then LuaCodegenPipelinePhase()
        return if (consumeProgram == null) lowering else lowering then LuaCodegenPipelinePhase(consumeProgram)
    }
}
