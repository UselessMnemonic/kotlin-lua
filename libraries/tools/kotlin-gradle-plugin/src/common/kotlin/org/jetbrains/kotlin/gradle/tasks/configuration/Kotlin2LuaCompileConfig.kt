/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.gradle.tasks.configuration

import org.jetbrains.kotlin.compilerRunner.GradleCompilerRunner
import org.jetbrains.kotlin.gradle.incremental.IncrementalModuleInfoBuildService
import org.jetbrains.kotlin.gradle.plugin.KotlinCompilationInfo
import org.jetbrains.kotlin.gradle.plugin.tcs
import org.jetbrains.kotlin.gradle.targets.lua.KotlinLuaCompilation
import org.jetbrains.kotlin.gradle.tasks.Kotlin2LuaCompile
import org.jetbrains.kotlin.gradle.tasks.KotlinLuaLink
import org.jetbrains.kotlin.gradle.utils.isProjectIsolationEnabled
import org.jetbrains.kotlin.gradle.utils.providerWithLazyConvention

internal class Kotlin2LuaCompileConfig(
    compilation: KotlinCompilationInfo,
) : AbstractKotlinCompileConfig<Kotlin2LuaCompile>(compilation) {
    init {
        // The module graph service requires cross-project access (KT-80262).
        val moduleInfo = if (project.isProjectIsolationEnabled) null else {
            IncrementalModuleInfoBuildService.registerIfAbsent(
                project,
                objectFactory.providerWithLazyConvention { GradleCompilerRunner.buildModulesInfo(project.gradle) },
            )
        }
        configureTask { task ->
            task.incremental = propertiesProvider.incrementalLua
            task.enableUnsafeIncrementalCompilationForMultiplatform.convention(false).finalizeValueOnRead()
            if (moduleInfo != null) {
                task.incrementalModuleInfoProvider.value(moduleInfo).disallowChanges()
            }
            task.runViaBuildToolsApi.convention(propertiesProvider.runKotlinLuaCompilerViaBuildToolsApi)
            val moduleName = if (compilation.isMain) project.name else "${project.name}-${compilation.compilationName}"
            val target = compilation.tcs.compilation.target
            task.description = "Compiles the Kotlin sources in $compilation to a Lua KLIB."
            task.destinationDirectory.convention(project.layout.buildDirectory.dir("lua/${target.name}/${compilation.compilationName}"))
            task.outputFileName.convention("$moduleName.klib")
            task.libraries.from(compilation.compileDependencyFiles)
        }
    }
}

internal class KotlinLuaLinkConfig(
    compilation: KotlinLuaCompilation,
) : AbstractKotlinCompileConfig<KotlinLuaLink>(KotlinCompilationInfo(compilation)) {
    init {
        configureTask { task ->
            task.runViaBuildToolsApi.convention(propertiesProvider.runKotlinLuaCompilerViaBuildToolsApi)
            // Like KotlinJsIrLinkConfig, apply compiler plugins only when producing the KLIB.
            task.pluginClasspath.setFrom(objectFactory.fileCollection())
            val compile = compilation.compileTaskProvider
            task.entryModule.set(compile.flatMap { it.outputFile })
            task.libraries.from(compile.map { it.libraries })
        }
    }
}
