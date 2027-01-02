/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.gradle.plugin

import org.gradle.api.Project
import org.gradle.api.tasks.TaskProvider
import org.jetbrains.kotlin.gradle.dsl.KotlinLuaCompilerOptions
import org.jetbrains.kotlin.gradle.tasks.Kotlin2LuaCompile
import org.jetbrains.kotlin.gradle.tasks.KotlinTasksProvider
import org.jetbrains.kotlin.gradle.tasks.configuration.Kotlin2LuaCompileConfig

internal class KotlinLuaSourceSetProcessor(
    tasksProvider: KotlinTasksProvider,
    kotlinCompilation: KotlinCompilationInfo,
) : KotlinSourceSetProcessor<Kotlin2LuaCompile>(
    tasksProvider, taskDescription = "Compiles the Kotlin sources in $kotlinCompilation to a Lua KLIB.",
    kotlinCompilation = kotlinCompilation
) {
    override fun doRegisterTask(project: Project, taskName: String): TaskProvider<Kotlin2LuaCompile> {
        val configAction = Kotlin2LuaCompileConfig(compilationInfo)
        applyStandardTaskConfiguration(configAction)
        configAction.configureTask { task ->
            val target = compilationInfo.tcs.compilation.target
            task.destinationDirectory.convention(project.layout.buildDirectory.dir("lua/${target.name}/${compilationInfo.compilationName}"))
        }
        return tasksProvider.registerKotlinLuaTask(
            project,
            taskName,
            compilationInfo.compilerOptions.options as KotlinLuaCompilerOptions,
            configAction
        )
    }

    override fun doTargetSpecificProcessing() {
        project.launchInStage(KotlinPluginLifecycle.Stage.AfterEvaluateBuildscript) {
            SubpluginEnvironment.loadSubplugins(project).addSubpluginOptions(project, compilationInfo.tcs.compilation)
        }
    }
}
