/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.gradle.plugin

import org.gradle.api.tasks.TaskProvider
import org.jetbrains.kotlin.gradle.plugin.mpp.internal
import org.jetbrains.kotlin.gradle.targets.lua.KotlinLuaCompilation
import org.jetbrains.kotlin.gradle.tasks.Kotlin2LuaCompile
import org.jetbrains.kotlin.gradle.tasks.registerTask

internal class KotlinLuaSourceSetProcessor(
    private val compilation: KotlinLuaCompilation,
) : KotlinCompilationProcessor<Kotlin2LuaCompile>(KotlinCompilationInfo(compilation)) {
    override val kotlinTask: TaskProvider<Kotlin2LuaCompile> = project.registerTask<Kotlin2LuaCompile>(
        compilationInfo.compileKotlinTaskName,
        listOf(compilation.options),
    ) { task ->
        val moduleName = if (compilationInfo.isMain) project.name else "${project.name}-${compilationInfo.compilationName}"
        task.description = "Compiles the Kotlin sources in $compilationInfo to a Lua KLIB."
        task.destinationDirectory.convention(project.layout.buildDirectory.dir("lua/${compilation.target.name}/${compilationInfo.compilationName}"))
        task.outputFileName.convention("$moduleName.klib")
        task.libraries.from(compilationInfo.compileDependencyFiles)
        task.friendPaths.from(compilationInfo.friendPaths)
        task.pluginClasspath.from(compilation.internal.configurations.pluginConfiguration)
        // KotlinCompilationK2MultiplatformConfigurator supplies fragments and refinement edges.
        task.source(task.multiplatformStructure.fragments.map { fragments -> fragments.map { it.sources } })
    }

    override fun run() {
        compilationInfo.classesDirs.from(kotlinTask.flatMap { it.outputFile })
        project.launchInStage(KotlinPluginLifecycle.Stage.AfterEvaluateBuildscript) {
            SubpluginEnvironment.loadSubplugins(project).addSubpluginOptions(project, compilation)
        }
    }
}
