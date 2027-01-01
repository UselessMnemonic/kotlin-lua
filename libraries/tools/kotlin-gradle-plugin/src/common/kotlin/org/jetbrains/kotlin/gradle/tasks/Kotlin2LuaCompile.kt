/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.gradle.tasks

import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.model.ObjectFactory
import org.gradle.api.provider.ListProperty
import org.gradle.api.tasks.Classpath
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.Nested
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.process.ExecOperations
import org.gradle.work.DisableCachingByDefault
import org.jetbrains.kotlin.cli.common.arguments.K2LuaCompilerArguments
import org.jetbrains.kotlin.compilerRunner.toArgumentStrings
import org.jetbrains.kotlin.gradle.dsl.KotlinLuaCompilerOptions
import org.jetbrains.kotlin.gradle.plugin.CompilerPluginConfig
import org.jetbrains.kotlin.gradle.plugin.KotlinCompilerArgumentsProducer.CreateCompilerArgumentsContext
import org.jetbrains.kotlin.gradle.utils.newInstance
import java.io.ByteArrayOutputStream
import javax.inject.Inject

@DisableCachingByDefault(because = "Lua compiler output relocatability has not been verified")
internal abstract class Kotlin2LuaCompile @Inject constructor(
    final override val compilerOptions: KotlinLuaCompilerOptions,
    objectFactory: ObjectFactory,
    private val execOperations: ExecOperations,
) : AbstractKotlinCompileTool<K2LuaCompilerArguments>(objectFactory), K2MultiplatformCompilationTask, KotlinCompilationTask<KotlinLuaCompilerOptions> {
    final override val multiplatformStructure: K2MultiplatformStructure = objectFactory.newInstance()
    final override val localStateDirectories: ConfigurableFileCollection = objectFactory.fileCollection()

    @get:Classpath
    abstract val pluginClasspath: ConfigurableFileCollection

    @get:Nested
    abstract val pluginOptions: ListProperty<CompilerPluginConfig>

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    val friendPaths: ConfigurableFileCollection = objectFactory.fileCollection()

    @get:Input
    val outputFileName = objectFactory.property(String::class.java)

    @get:Internal
    val outputFile = destinationDirectory.file(outputFileName)

    init {
        // Lua has no Build Tools API compilation operation yet.
        runViaBuildToolsApi.set(false)
        generateCompilerRefIndex.set(false)
    }

    override fun createCompilerArguments(context: CreateCompilerArgumentsContext): K2LuaCompilerArguments =
        KotlinLuaCompilerArgumentsProducer(
            compilerOptions, multiplatformStructure, sources.asFileTree, libraries, outputFile.get().asFile, sourceFileFilter, friendPaths,
            pluginClasspath, pluginOptions
        ).createCompilerArguments(context)

    @TaskAction
    fun compile() {
        validateCompilerClasspath()
        val diagnostics = ByteArrayOutputStream()
        val result = execOperations.javaexec {
            it.classpath = defaultCompilerClasspath
            it.mainClass.set("org.jetbrains.kotlin.cli.lua.K2LuaCompiler")
            it.args(createCompilerArguments().toArgumentStrings())
            it.errorOutput = diagnostics
            it.isIgnoreExitValue = true
        }
        if (result.exitValue != 0) throw GradleException("Kotlin/Lua compiler exited with ${result.exitValue}\n$diagnostics")
        if (diagnostics.size() != 0) logger.warn(diagnostics.toString())
    }
}
