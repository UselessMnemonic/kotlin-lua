/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.incremental

import org.jetbrains.kotlin.build.GeneratedFile
import org.jetbrains.kotlin.build.report.*
import org.jetbrains.kotlin.build.report.metrics.BuildAttribute
import org.jetbrains.kotlin.build.report.metrics.BuildPerformanceMetric
import org.jetbrains.kotlin.build.report.metrics.BuildTimeMetric
import org.jetbrains.kotlin.cli.common.ExitCode
import org.jetbrains.kotlin.cli.common.arguments.K2LuaCompilerArguments
import org.jetbrains.kotlin.cli.common.messages.MessageCollector
import org.jetbrains.kotlin.cli.jvm.plugins.PluginsLoader
import org.jetbrains.kotlin.cli.lua.K2LuaCompiler
import org.jetbrains.kotlin.cli.pipeline.lua.LuaIncrementalResultsConsumer
import org.jetbrains.kotlin.config.Services
import org.jetbrains.kotlin.incremental.components.ExpectActualTracker
import org.jetbrains.kotlin.incremental.components.ICFileMappingTracker
import org.jetbrains.kotlin.incremental.components.LookupTracker
import org.jetbrains.kotlin.incremental.dirtyFiles.getClasspathChanges
import org.jetbrains.kotlin.incremental.dirtyFiles.getRemovedClassesChanges
import org.jetbrains.kotlin.incremental.js.IncrementalDataProvider
import org.jetbrains.kotlin.incremental.js.IncrementalResultsConsumer
import org.jetbrains.kotlin.incremental.multiproject.EmptyModulesApiHistory
import org.jetbrains.kotlin.incremental.multiproject.ModulesApiHistory
import org.jetbrains.kotlin.progress.CompilationCanceledStatus
import java.io.File

/** The working directory is owned by this compilation and cleared on rebuild. */
class IncrementalLuaCompilerRunner(
    workingDir: File,
    reporter: BuildReporter<BuildTimeMetric, BuildPerformanceMetric>,
    buildHistoryFile: File,
    override val modulesApiHistory: ModulesApiHistory = EmptyModulesApiHistory,
    icFeatures: IncrementalCompilationFeatures = IncrementalCompilationFeatures.DEFAULT_CONFIGURATION,
    pluginsLoader: PluginsLoader? = null,
    override val lookupTrackerDelegate: LookupTracker = LookupTracker.DO_NOTHING,
) : IncrementalCompilerRunner<K2LuaCompilerArguments, IncrementalLuaCachesManager>(
    workingDir,
    "caches-lua",
    reporter,
    buildHistoryFile = buildHistoryFile,
    outputDirs = null,
    icFeatures = icFeatures,
    pluginsLoader = pluginsLoader,
) {
    override val shouldTrackChangesInLookupCache
        get() = false

    override val shouldTrackLibrarySetChanges
        get() = true

    override val shouldStoreFullFqNamesInLookupCache
        get() = icFeatures.withAbiSnapshot

    override fun createCacheManager(icContext: IncrementalCompilationContext, args: K2LuaCompilerArguments): IncrementalLuaCachesManager {
        return IncrementalLuaCachesManager(icContext, cacheDirectory).also { caches ->
            icContext.compilerGeneratedSyntheticSources.addAll(caches.compilerPluginFilesCache.getSourceFilesGeneratedByPlugins())
        }
    }

    // The CLI atomically replaces one packed KLIB. Its parent may contain unrelated files,
    // so the shared rebuild path must only clean the working directory.
    override fun destinationDir(args: K2LuaCompilerArguments): File = workingDir

    override fun classpathForLibrarySetSnapshot(args: K2LuaCompilerArguments): List<File> =
        args.libraries.orEmpty().split(File.pathSeparator).filter { it.isNotEmpty() }.map(::File)

    override fun calculateSourcesToCompile(
        caches: IncrementalLuaCachesManager,
        changedFiles: ChangedFiles.DeterminableFiles.Known,
        args: K2LuaCompilerArguments,
        messageCollector: MessageCollector,
        classpathAbiSnapshots: Map<String, AbiSnapshot>
    ): CompilationMode {
        if (!File(requireNotNull(args.outputFile)).isFile) {
            return CompilationMode.Rebuild(BuildAttribute.UNKNOWN_CHANGES_IN_GRADLE_INPUTS)
        }
        val history = requireNotNull(buildHistoryFile)
        if (!icFeatures.withAbiSnapshot && !history.isFile) {
            return CompilationMode.Rebuild(BuildAttribute.NO_BUILD_HISTORY)
        }
        val lastBuildInfo = BuildInfo.read(lastBuildInfoFile, messageCollector)
            ?: return CompilationMode.Rebuild(BuildAttribute.INVALID_LAST_BUILD_INFO)

        val dirtyFiles = dirtyFilesProvider.getInitializedDirtyFiles(caches, changedFiles)

        val libs = classpathForLibrarySetSnapshot(args)
        val classpathChanges = getClasspathChanges(
            libs, changedFiles, lastBuildInfo, modulesApiHistory, reporter,
            mapOf(), false, caches.platformCache,
            caches.lookupCache.lookupSymbols.map { if (it.scope.isBlank()) it.name else it.scope }.distinct()
        )

        when (classpathChanges) {
            is ChangesEither.Unknown -> {
                reporter.info { "Could not get classpath's changes: ${classpathChanges.reason}" }
                return CompilationMode.Rebuild(classpathChanges.reason)
            }
            is ChangesEither.Known -> {
                dirtyFiles.addByDirtySymbols(classpathChanges.lookupSymbols)
                dirtyFiles.addByDirtyClasses(classpathChanges.fqNames)
            }
        }

        val removedClassesChanges = getRemovedClassesChanges(caches, changedFiles, kotlinSourceFilesExtensions, reporter)
        dirtyFiles.addByDirtySymbols(removedClassesChanges.dirtyLookupSymbols)
        dirtyFiles.addByDirtyClasses(removedClassesChanges.dirtyClassesFqNames)
        dirtyFiles.addByDirtyClasses(removedClassesChanges.dirtyClassesFqNamesForceRecompile)

        if (dirtyFiles.isEmpty() && changedFiles.removed.isNotEmpty()) {
            return CompilationMode.Rebuild(BuildAttribute.DEP_CHANGE_REMOVED_ENTRY)
        }
        return CompilationMode.Incremental(dirtyFiles)
    }

    override fun makeServices(
        args: K2LuaCompilerArguments,
        lookupTracker: LookupTracker,
        expectActualTracker: ExpectActualTracker,
        fileMappingTracker: ICFileMappingTracker,
        caches: IncrementalLuaCachesManager,
        dirtySources: Set<File>,
        isIncremental: Boolean,
        compilationCanceledStatus: CompilationCanceledStatus,
    ): Services.Builder =
        super.makeServices(
            args,
            lookupTracker,
            expectActualTracker,
            fileMappingTracker,
            caches,
            dirtySources,
            isIncremental,
            compilationCanceledStatus
        ).apply {
            if (isIncremental) {
                register(IncrementalDataProvider::class.java, caches.platformCache.dataProvider())
            }

            register(IncrementalResultsConsumer::class.java, LuaIncrementalResultsConsumer())
        }

    override fun updateCaches(
        services: Services,
        caches: IncrementalLuaCachesManager,
        generatedFiles: List<GeneratedFile>,
        changesCollector: ChangesCollector
    ) {
        val incrementalResults = services[IncrementalResultsConsumer::class.java] as LuaIncrementalResultsConsumer

        caches.platformCache.update(incrementalResults, changesCollector)
    }

    override fun runCompiler(
        sourcesToCompile: List<File>,
        args: K2LuaCompilerArguments,
        caches: IncrementalLuaCachesManager,
        services: Services,
        messageCollector: MessageCollector,
        allSources: List<File>,
        isIncremental: Boolean
    ): Pair<ExitCode, Collection<File>> {
        require(args.outputFile?.endsWith(".klib") == true && args.includes == null)
        val freeArgsBackup = args.freeArgs
        try {
            args.freeArgs += sourcesToCompile.map { it.absolutePath }
            return K2LuaCompiler().exec(messageCollector, services, args) to sourcesToCompile
        } finally {
            args.freeArgs = freeArgsBackup
        }
    }
}
