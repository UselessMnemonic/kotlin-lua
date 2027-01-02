/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.gradle.tasks

import org.gradle.api.file.FileCollection
import org.gradle.api.model.ObjectFactory
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Internal
import org.gradle.work.InputChanges
import org.gradle.workers.WorkerExecutor
import org.jetbrains.kotlin.cli.common.arguments.K2LuaCompilerArguments
import org.jetbrains.kotlin.compilerRunner.GradleCompilerEnvironment
import org.jetbrains.kotlin.compilerRunner.IncrementalCompilationEnvironment
import org.jetbrains.kotlin.compilerRunner.OutputItemsCollectorImpl
import org.jetbrains.kotlin.gradle.dsl.*
import org.jetbrains.kotlin.gradle.internal.tasks.allOutputFiles
import org.jetbrains.kotlin.gradle.logging.GradleErrorMessageCollector
import org.jetbrains.kotlin.gradle.logging.GradlePrintingMessageCollector
import org.jetbrains.kotlin.gradle.plugin.KotlinCompilerArgumentsProducer.CreateCompilerArgumentsContext
import org.jetbrains.kotlin.gradle.plugin.KotlinCompilerArgumentsProducer.CreateCompilerArgumentsContext.Companion.create
import org.jetbrains.kotlin.gradle.report.BuildReportMode
import org.jetbrains.kotlin.gradle.utils.getFile
import org.jetbrains.kotlin.gradle.utils.newInstance
import org.jetbrains.kotlin.gradle.utils.toPathsArray
import org.jetbrains.kotlin.incremental.ClasspathChanges
import javax.inject.Inject

@CacheableTask
internal abstract class Kotlin2LuaCompile @Inject constructor(
    final override val compilerOptions: KotlinLuaCompilerOptions,
    objectFactory: ObjectFactory,
    workerExecutor: WorkerExecutor,
) : AbstractKotlinCompile<K2LuaCompilerArguments>(objectFactory, workerExecutor),
    K2MultiplatformCompilationTask,
    KotlinCompilationTask<KotlinLuaCompilerOptions> {
    final override val multiplatformStructure: K2MultiplatformStructure = objectFactory.newInstance()

    @get:Input
    val outputFileName = objectFactory.property(String::class.java)

    @get:Internal
    val outputFile = destinationDirectory.file(outputFileName)

    private val rootProjectDir = project.rootDir

    // -Xklib-relative-path-base uses commas to separate paths.
    private val klibPathBase = projectLayout.projectDirectory.asFile.takeUnless { ',' in it.absolutePath }

    // Gradle fingerprints sources relative to each source root. KLIB paths also include the root itself.
    @get:Input
    internal val klibSourcePaths: List<String>
        get() {
            val base = klibPathBase
            return sources.asFileTree.files.map { file ->
                if (base != null && file.startsWith(base)) file.relativeTo(base).invariantSeparatorsPath else file.absolutePath
            }.sorted()
        }

    init {
        generateCompilerRefIndex.set(false)
        compilerOptions.verbose.convention(logger.isDebugEnabled)
    }

    override fun createCompilerArguments(context: CreateCompilerArgumentsContext) = context.create<K2LuaCompilerArguments> {
        primitive { args ->
            args.multiPlatform = multiPlatformEnabled.get()
            args.pluginOptions = (pluginOptions.toSingleCompilerPluginOptions() + kotlinPluginData?.orNull?.options)
                .arguments.toTypedArray()
            if (reportingSettings().buildReportMode == BuildReportMode.VERBOSE) {
                args.reportPerf = true
            }

            KotlinLuaCompilerOptionsHelper.fillCompilerArguments(compilerOptions, args)
            args.outputFile = outputFile.get().asFile.absolutePath
            if (args.multiPlatform) {
                args.fragments = multiplatformStructure.fragmentsCompilerArgs
                args.fragmentRefines = multiplatformStructure.fragmentRefinesCompilerArgs
            }
            explicitApiMode.orNull?.run { args.explicitApi = toCompilerValue() }
            returnValueCheckerMode.orNull?.run { args.returnValueChecker = toCompilerValue() }
        }

        pluginClasspath { args ->
            args.pluginClasspaths = runSafe {
                listOfNotNull(pluginClasspath, kotlinPluginData?.orNull?.classpath).reduce(FileCollection::plus).toPathsArray()
            } ?: emptyArray()
        }

        dependencyClasspath { args ->
            args.friendModules = runSafe { friendPaths.asPath.takeIf { it.isNotEmpty() } }
            args.libraries = runSafe { libraries.asPath.takeIf { it.isNotEmpty() } }
        }

        sources { args ->
            val files = sources.asFileTree.files
            if (files.isNotEmpty() && klibPathBase != null) {
                args.relativePathBases += klibPathBase.absolutePath
            }
            if (multiPlatformEnabled.get()) {
                args.fragmentSources = multiplatformStructure.fragmentSourcesCompilerArgs(files, sourceFileFilter)
            }
            args.freeArgs += files.map { it.absolutePath }
        }
    }

    override fun callCompilerAsync(
        args: K2LuaCompilerArguments,
        inputChanges: InputChanges,
        taskOutputsBackup: TaskOutputsBackup?,
    ) {
        val collector = GradleErrorMessageCollector(logger, GradlePrintingMessageCollector(logger, args.allWarningsAsErrors))
        val environment = GradleCompilerEnvironment(
            defaultCompilerClasspath, collector, OutputItemsCollectorImpl(),
            outputFiles = allOutputFiles(),
            reportingSettings = reportingSettings(),
            incrementalCompilationEnvironment = if (isIncrementalCompilationEnabled()) {
                IncrementalCompilationEnvironment(
                    getChangedFiles(inputChanges, incrementalProps),
                    ClasspathChanges.NotAvailableForJSCompiler,
                    taskBuildCacheableOutputDirectory.get().asFile,
                    rootProjectDir = rootProjectDir,
                    buildDir = projectLayout.buildDirectory.getFile(),
                    multiModuleICSettings = multiModuleICSettings,
                    icFeatures = makeIncrementalCompilationFeatures(),
                )
            } else null,
            compilerArgumentsLogLevel = kotlinCompilerArgumentsLogLevel.get(),
            toolingDiagnosticsContext = toolingDiagnosticsContext,
            toolingDiagnosticsCollector = toolingDiagnosticsCollector,
        )
        val runner = compilerRunner.get()
        runner.runLuaCompilerAsync(args, environment, taskOutputsBackup)
        runner.errorsFiles?.let { collector.flush(it) }
    }
}
