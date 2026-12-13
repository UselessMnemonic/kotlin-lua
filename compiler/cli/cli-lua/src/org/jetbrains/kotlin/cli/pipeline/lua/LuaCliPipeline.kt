/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.cli.pipeline.lua

import org.jetbrains.kotlin.cli.CliDiagnostics.COMPILER_ARGUMENTS_ERROR
import org.jetbrains.kotlin.cli.common.arguments.K2LuaCompilerArguments
import org.jetbrains.kotlin.cli.pipeline.AbstractCliPipeline
import org.jetbrains.kotlin.cli.pipeline.AbstractConfigurationPhase
import org.jetbrains.kotlin.cli.pipeline.ArgumentsPipelineArtifact
import org.jetbrains.kotlin.cli.pipeline.CheckCompilationErrors
import org.jetbrains.kotlin.cli.pipeline.ConfigurationUpdater
import org.jetbrains.kotlin.cli.report
import org.jetbrains.kotlin.config.CompilerConfiguration
import org.jetbrains.kotlin.config.targetPlatform
import org.jetbrains.kotlin.lua.config.LuaTarget
import org.jetbrains.kotlin.lua.config.luaTarget
import org.jetbrains.kotlin.metadata.deserialization.MetadataVersion
import org.jetbrains.kotlin.platform.lua.LuaPlatforms
import org.jetbrains.kotlin.util.PerformanceManager

internal class LuaCliPipeline(override val defaultPerformanceManager: PerformanceManager) : AbstractCliPipeline<K2LuaCompilerArguments>() {
    override fun createCompoundPhase(arguments: K2LuaCompilerArguments) = LuaConfigurationPipelinePhase
}

internal object LuaConfigurationPipelinePhase : AbstractConfigurationPhase<K2LuaCompilerArguments>(
    name = "LuaConfigurationPipelinePhase",
    postActions = setOf(CheckCompilationErrors.CheckDiagnosticCollector),
    configurationUpdaters = listOf(LuaConfigurationUpdater),
) {
    override fun createMetadataVersion(versionArray: IntArray) = MetadataVersion(*versionArray)
}

object LuaConfigurationUpdater : ConfigurationUpdater<K2LuaCompilerArguments>() {
    override fun fillConfiguration(input: ArgumentsPipelineArtifact<K2LuaCompilerArguments>, configuration: CompilerConfiguration) {
        fillConfiguration(input.arguments, configuration)
    }

    fun fillConfiguration(arguments: K2LuaCompilerArguments, configuration: CompilerConfiguration) {
        configuration.targetPlatform = LuaPlatforms.defaultLuaPlatform
        val value = arguments.luaTarget
        if (value == null && arguments.version && arguments.freeArgs.isEmpty()) return

        val target = value?.let(LuaTarget::fromString)
        if (target == null) {
            val problem = if (value == null) "Missing required -lua-target" else "Unknown Lua target: $value"
            configuration.report(COMPILER_ARGUMENTS_ERROR, "$problem. Supported values: ${LuaTarget.entries.joinToString { it.description }}")
            return
        }
        configuration.luaTarget = target
    }
}
