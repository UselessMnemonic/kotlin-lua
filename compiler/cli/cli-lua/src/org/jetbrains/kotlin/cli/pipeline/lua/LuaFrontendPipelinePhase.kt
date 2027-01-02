/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.cli.pipeline.lua

import org.jetbrains.kotlin.CoreEnvironmentDeprecation
import org.jetbrains.kotlin.backend.common.serialization.toIoFileOrNull
import org.jetbrains.kotlin.cli.CliDiagnostics.COMPILER_ARGUMENTS_ERROR
import org.jetbrains.kotlin.cli.common.*
import org.jetbrains.kotlin.cli.jvm.compiler.EnvironmentConfigFiles
import org.jetbrains.kotlin.cli.jvm.compiler.KotlinCoreEnvironment
import org.jetbrains.kotlin.cli.jvm.compiler.toVfsBasedProjectEnvironment
import org.jetbrains.kotlin.cli.pipeline.*
import org.jetbrains.kotlin.cli.report
import org.jetbrains.kotlin.compiler.plugin.getCompilerExtensions
import org.jetbrains.kotlin.config.moduleName
import org.jetbrains.kotlin.config.parserMode
import org.jetbrains.kotlin.config.perfManager
import org.jetbrains.kotlin.fir.DependencyListForCliModule
import org.jetbrains.kotlin.fir.extensions.FirExtensionRegistrar
import org.jetbrains.kotlin.fir.pipeline.*
import org.jetbrains.kotlin.fir.session.KlibIcData
import org.jetbrains.kotlin.fir.session.KlibIcMetadataComponent
import org.jetbrains.kotlin.ir.backend.js.getSerializedData
import org.jetbrains.kotlin.ir.backend.lua.loadLuaKlibs
import org.jetbrains.kotlin.js.config.incrementalDataProvider
import org.jetbrains.kotlin.library.impl.klibIrComponentFromFiles
import org.jetbrains.kotlin.lua.config.friendLibraries
import org.jetbrains.kotlin.lua.config.includes
import org.jetbrains.kotlin.lua.config.libraries
import org.jetbrains.kotlin.lua.config.outputFile
import org.jetbrains.kotlin.name.Name
import org.jetbrains.kotlin.util.PhaseType
import org.jetbrains.kotlin.util.PotentiallyIncorrectPhaseTimeMeasurement
import java.io.File

internal object LuaFrontendPipelinePhase : PipelinePhase<ConfigurationPipelineArtifact, LuaFrontendPipelineArtifact>(
    name = "LuaFrontendPipelinePhase",
    postActions = setOf(PerformanceNotifications.AnalysisFinished, CheckCompilationErrors.CheckDiagnosticCollector),
) {
    override fun executePhase(input: ConfigurationPipelineArtifact): LuaFrontendPipelineArtifact? {
        val (configuration, rootDisposable) = input
        if (!configuration.parserMode.treeBased) {
            configuration.report(COMPILER_ARGUMENTS_ERROR, "Kotlin/Lua requires the light tree parser")
            return null
        }
        @OptIn(CoreEnvironmentDeprecation::class)
        val environment = KotlinCoreEnvironment.createForProduction(rootDisposable, configuration, EnvironmentConfigFiles.LUA_CONFIG_FILES)
        configuration.perfManager?.let {
            @OptIn(PotentiallyIncorrectPhaseTimeMeasurement::class)
            it.notifyCurrentPhaseFinishedIfNeeded()
            it.notifyPhaseStarted(PhaseType.Analysis)
        }
        val sources = collectSources(configuration, environment.toVfsBasedProjectEnvironment())
        val diagnostics = configuration.diagnosticsCollector
        if (diagnostics.hasErrors) return null
        val cleanFiles = if (configuration.outputFile?.endsWith(".klib") == true) {
            configuration.incrementalDataProvider?.getSerializedData(sources.allFiles.mapNotNullTo(mutableSetOf()) { it.toIoFileOrNull() })
        } else null
        if (sources.isEmpty() && configuration.includes == null && cleanFiles.isNullOrEmpty()) {
            if (!configuration.printVersion) configuration.report(COMPILER_ARGUMENTS_ERROR, "No source files")
            return null
        }

        val paths = configuration.libraries
        if (paths.isEmpty()) {
            configuration.report(COMPILER_ARGUMENTS_ERROR, "Specify the common standard library metadata with -libraries")
            return null
        }
        val libraries = loadLuaKlibs(configuration)
        if (diagnostics.hasErrors) return null

        val moduleName = Name.special("<${configuration.moduleName!!}>")
        val sessions = prepareLuaSessions(
            files = sources.allFiles,
            configuration = configuration,
            rootModuleName = moduleName,
            resolvedLibraries = libraries.all,
            libraryList = DependencyListForCliModule.build(moduleName) {
                dependencies(paths)
                friendDependencies(configuration.friendLibraries)
            },
            extensionRegistrars = configuration.getCompilerExtensions(FirExtensionRegistrar),
            isCommonSource = sources.isCommonSourceForLt,
            fileBelongsToModule = sources.fileBelongsToModuleForLt,
            icData = cleanFiles?.takeIf { it.isNotEmpty() }?.let { files ->
                KlibIcData(
                    KlibIcMetadataComponent(files.associate { File(requireNotNull(it.path)) to it.metadata }),
                    klibIrComponentFromFiles(files.mapNotNull { it.irInlineData }),
                )
            },
        )
        val outputs = sessions.map { (session, files) ->
            buildResolveAndCheckFirViaLightTree(session, files, diagnostics, configuration.perfManager?.let { it::addSourcesStats })
        }
        outputs.runPlatformCheckers(diagnostics)
        return LuaFrontendPipelineArtifact(AllModulesFrontendOutput(outputs), configuration, libraries.all, cleanFiles.orEmpty())
    }
}
