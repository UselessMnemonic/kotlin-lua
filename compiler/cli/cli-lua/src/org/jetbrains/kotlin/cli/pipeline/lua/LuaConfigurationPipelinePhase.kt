/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.cli.pipeline.lua

import org.jetbrains.kotlin.cli.CliDiagnostics.COMPILER_ARGUMENTS_ERROR
import org.jetbrains.kotlin.cli.common.allowKotlinPackage
import org.jetbrains.kotlin.cli.common.arguments.K2LuaCompilerArguments
import org.jetbrains.kotlin.cli.common.arguments.cliArgument
import org.jetbrains.kotlin.cli.common.checkForUnexpectedKlibLibraries
import org.jetbrains.kotlin.cli.common.config.addKotlinSourceRoot
import org.jetbrains.kotlin.cli.common.kotlinPaths
import org.jetbrains.kotlin.cli.pipeline.AbstractConfigurationPhase
import org.jetbrains.kotlin.cli.pipeline.ArgumentsPipelineArtifact
import org.jetbrains.kotlin.cli.pipeline.CheckCompilationErrors
import org.jetbrains.kotlin.cli.pipeline.ConfigurationUpdater
import org.jetbrains.kotlin.cli.report
import org.jetbrains.kotlin.config.*
import org.jetbrains.kotlin.incremental.components.ExpectActualTracker
import org.jetbrains.kotlin.incremental.components.ICFileMappingTracker
import org.jetbrains.kotlin.incremental.components.LookupTracker
import org.jetbrains.kotlin.incremental.js.IncrementalDataProvider
import org.jetbrains.kotlin.incremental.js.IncrementalNextRoundChecker
import org.jetbrains.kotlin.incremental.js.IncrementalResultsConsumer
import org.jetbrains.kotlin.js.config.incrementalDataProvider
import org.jetbrains.kotlin.js.config.incrementalNextRoundChecker
import org.jetbrains.kotlin.js.config.incrementalResultsConsumer
import org.jetbrains.kotlin.lua.config.LuaTarget
import org.jetbrains.kotlin.lua.config.dce
import org.jetbrains.kotlin.lua.config.friendLibraries
import org.jetbrains.kotlin.lua.config.includes
import org.jetbrains.kotlin.lua.config.integerDivisionCheck
import org.jetbrains.kotlin.lua.config.libraries
import org.jetbrains.kotlin.lua.config.luaEnableArrayRangeChecks
import org.jetbrains.kotlin.lua.config.luaIntegerWidth
import org.jetbrains.kotlin.lua.config.luaLongAsNumber
import org.jetbrains.kotlin.lua.config.luaTarget
import org.jetbrains.kotlin.lua.config.outputFile
import org.jetbrains.kotlin.lua.config.luaStrongNumberCheck
import org.jetbrains.kotlin.metadata.deserialization.MetadataVersion
import org.jetbrains.kotlin.platform.lua.LuaPlatforms
import java.io.File

internal object LuaConfigurationPipelinePhase : AbstractConfigurationPhase<K2LuaCompilerArguments>(
    name = "LuaConfigurationPipelinePhase",
    postActions = setOf(CheckCompilationErrors.CheckDiagnosticCollector),
    configurationUpdaters = listOf(LuaConfigurationUpdater),
) {
    override fun createMetadataVersion(versionArray: IntArray) = MetadataVersion(*versionArray)
}

object LuaConfigurationUpdater : ConfigurationUpdater<K2LuaCompilerArguments>() {
    override fun fillConfiguration(input: ArgumentsPipelineArtifact<K2LuaCompilerArguments>, configuration: CompilerConfiguration) {
        val services = input.services
        configuration.incrementalNextRoundChecker = services[IncrementalNextRoundChecker::class.java]
        configuration.incrementalDataProvider = services[IncrementalDataProvider::class.java]
        configuration.incrementalResultsConsumer = services[IncrementalResultsConsumer::class.java]
        configuration.lookupTracker = services[LookupTracker::class.java]
        configuration.expectActualTracker = services[ExpectActualTracker::class.java]
        configuration.fileMappingTracker = services[ICFileMappingTracker::class.java]
        fillConfiguration(input.arguments, configuration)
    }

    fun fillConfiguration(arguments: K2LuaCompilerArguments, configuration: CompilerConfiguration) {
        configuration.targetPlatform = LuaPlatforms.defaultLuaPlatform
        configuration.klibRelativePathBases += arguments.relativePathBases
        val value = arguments.luaTarget
        if (value == null && arguments.version && arguments.freeArgs.isEmpty() && arguments.includes == null) return

        val target = value?.let(LuaTarget::fromString)
        if (target == null) {
            val problem = if (value == null) "Missing required -lua-target" else "Unknown Lua target: $value"
            configuration.report(COMPILER_ARGUMENTS_ERROR, "$problem. Supported values: ${LuaTarget.entries.joinToString { it.description }}")
            return
        }
        val width = arguments.luaIntegerWidth
        if (target != LuaTarget.LUA_5_3 && (width != null || arguments.luaStrongNumberCheck || arguments.luaLongAsNumber)) {
            configuration.report(COMPILER_ARGUMENTS_ERROR, "Lua integer width, Long erasure and strong number checks require Lua 5.3.")
            return
        }
        if (target == LuaTarget.LUA_5_3) {
            configuration.luaIntegerWidth = when (width) {
                "64" -> 64
                null, "32" -> 32
                else -> {
                    configuration.report(COMPILER_ARGUMENTS_ERROR, "Invalid Lua integer width '$width'. Expected '32' or '64'.")
                    return
                }
            }
            if (arguments.luaLongAsNumber && configuration.luaIntegerWidth != 64) {
                configuration.report(COMPILER_ARGUMENTS_ERROR, "Option '-Xlua-long-as-number' requires '-Xlua-integer-width=64'.")
                return
            }
            configuration.luaLongAsNumber = arguments.luaLongAsNumber
            configuration.luaStrongNumberCheck = arguments.luaStrongNumberCheck
        }
        configuration.luaTarget = target
        configuration.dce = arguments.irDce
        configuration.luaEnableArrayRangeChecks = arguments.luaEnableArrayRangeChecks
        configuration.integerDivisionCheck = arguments.integerDivisionCheck
        arguments.outputFile?.let { configuration.outputFile = it }
        configuration.moduleName = arguments.outputFile?.let { File(it) }?.takeIf { it.extension == "klib" }?.nameWithoutExtension ?: "main"
        configuration.allowKotlinPackage = arguments.allowKotlinPackage
        // An explicit search path also supports compiling the stdlib itself.
        configuration.libraries = arguments.libraries?.split(File.pathSeparatorChar)?.filter { it.isNotBlank() }
            ?: configuration.distributionLibraries(target)
        val friends = arguments.friendModules?.split(File.pathSeparatorChar)?.filter { it.isNotBlank() }.orEmpty()
        configuration.checkForUnexpectedKlibLibraries(
            librariesToCheck = friends,
            librariesToCheckArgument = K2LuaCompilerArguments::friendModules.cliArgument,
            allLibraries = configuration.libraries,
            allLibrariesArgument = K2LuaCompilerArguments::libraries.cliArgument,
        )
        configuration.friendLibraries = friends
        arguments.includes?.let { path ->
            val problem = when {
                path.isBlank() -> "Specify the path to a Kotlin/Lua KLIB with -Xinclude."
                arguments.freeArgs.isNotEmpty() -> "Source files cannot be combined with -Xinclude."
                arguments.outputFile == null || arguments.outputFile?.endsWith(".klib") == true ->
                    "Option '-Xinclude' requires a Lua script output."
                else -> null
            }
            if (problem != null) {
                configuration.report(COMPILER_ARGUMENTS_ERROR, problem)
                return
            }
            configuration.includes = path
            configuration.libraries = (configuration.libraries + path).distinct()
        }
        val commonSources = arguments.commonSources.toSet()
        val structure = configuration.hmppModuleStructure
        for (path in arguments.freeArgs) {
            configuration.addKotlinSourceRoot(path, path in commonSources, structure?.getModuleNameForSource(path))
        }
    }

    private fun CompilerConfiguration.distributionLibraries(target: LuaTarget): List<String> {
        val directory = kotlinPaths?.libPath ?: return emptyList()
        val metadata = directory.resolve("kotlin-stdlib-common.klib")
        if (!metadata.isFile) return emptyList()
        val library = when (target) {
            LuaTarget.LUAU -> "kotlin-stdlib-luau.klib"
            LuaTarget.LUA_5_1, LuaTarget.LUA_5_3 -> "kotlin-stdlib-lua.klib"
        }
        return listOf(metadata.path, directory.resolve(library).path)
    }
}
