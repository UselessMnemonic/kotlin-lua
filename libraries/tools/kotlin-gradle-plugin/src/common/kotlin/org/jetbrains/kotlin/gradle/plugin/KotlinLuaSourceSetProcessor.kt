/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.gradle.plugin

import org.gradle.api.tasks.TaskProvider
import org.jetbrains.kotlin.gradle.targets.lua.KotlinLuaCompilation
import org.jetbrains.kotlin.gradle.tasks.Kotlin2LuaCompile
import org.jetbrains.kotlin.gradle.tasks.KotlinTasksProvider
import org.jetbrains.kotlin.gradle.tasks.configuration.Kotlin2LuaCompileConfig

internal class KotlinLuaSourceSetProcessor(
    private val compilation: KotlinLuaCompilation,
) : KotlinCompilationProcessor<Kotlin2LuaCompile>(KotlinCompilationInfo(compilation)) {
    override val kotlinTask: TaskProvider<Kotlin2LuaCompile> = KotlinTasksProvider().registerKotlinLuaTask(
        project,
        compilationInfo.compileKotlinTaskName,
        compilation.options,
        Kotlin2LuaCompileConfig(compilationInfo),
    )

    override fun run() {
        compilationInfo.classesDirs.from(kotlinTask.flatMap { it.outputFile })
        project.launchInStage(KotlinPluginLifecycle.Stage.AfterEvaluateBuildscript) {
            SubpluginEnvironment.loadSubplugins(project).addSubpluginOptions(project, compilation)
        }
    }
}
