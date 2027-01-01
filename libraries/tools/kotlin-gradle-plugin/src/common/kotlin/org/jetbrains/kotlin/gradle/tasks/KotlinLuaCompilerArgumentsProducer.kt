/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.gradle.tasks

import org.gradle.api.file.FileCollection
import org.gradle.api.file.FileTree
import org.gradle.api.provider.ListProperty
import org.gradle.api.tasks.util.PatternFilterable
import org.jetbrains.kotlin.cli.common.arguments.K2LuaCompilerArguments
import org.jetbrains.kotlin.gradle.dsl.KotlinLuaCompilerOptions
import org.jetbrains.kotlin.gradle.dsl.KotlinLuaCompilerOptionsHelper
import org.jetbrains.kotlin.gradle.plugin.CompilerPluginConfig
import org.jetbrains.kotlin.gradle.plugin.KotlinCompilerArgumentsProducer
import org.jetbrains.kotlin.gradle.plugin.KotlinCompilerArgumentsProducer.CreateCompilerArgumentsContext
import org.jetbrains.kotlin.gradle.plugin.KotlinCompilerArgumentsProducer.CreateCompilerArgumentsContext.Companion.create
import org.jetbrains.kotlin.gradle.utils.toPathsArray
import java.io.File

internal class KotlinLuaCompilerArgumentsProducer(
    private val compilerOptions: KotlinLuaCompilerOptions,
    private val multiplatformStructure: K2MultiplatformStructure,
    private val sources: FileTree,
    private val libraries: FileCollection,
    private val outputFile: File? = null,
    private val sourceFileFilter: PatternFilterable? = null,
    private val friendPaths: FileCollection? = null,
    private val pluginClasspath: FileCollection? = null,
    private val pluginOptions: ListProperty<CompilerPluginConfig>? = null,
) : KotlinCompilerArgumentsProducer {
    override fun createCompilerArguments(context: CreateCompilerArgumentsContext) = context.create<K2LuaCompilerArguments> {
        primitive { args ->
            KotlinLuaCompilerOptionsHelper.fillCompilerArguments(compilerOptions, args)
            args.multiPlatform = true
            args.pluginOptions = pluginOptions?.toSingleCompilerPluginOptions()?.arguments.orEmpty().toTypedArray()
            args.outputFile = outputFile?.absolutePath
            args.fragments = multiplatformStructure.fragmentsCompilerArgs
            args.fragmentRefines = multiplatformStructure.fragmentRefinesCompilerArgs
        }
        pluginClasspath { args ->
            args.pluginClasspaths = runSafe { pluginClasspath?.toPathsArray() } ?: emptyArray()
        }
        dependencyClasspath { args ->
            args.friendModules = runSafe {
                friendPaths?.files?.takeIf { it.isNotEmpty() }?.joinToString(File.pathSeparator) { it.absolutePath }
            }
            args.libraries = runSafe {
                libraries.files.takeIf { it.isNotEmpty() }?.joinToString(File.pathSeparator) { it.absolutePath }
            }
        }
        sources { args ->
            val files = sources.files
            args.fragmentSources = multiplatformStructure.fragmentSourcesCompilerArgs(files, sourceFileFilter)
            args.freeArgs += files.map { it.absolutePath }
        }
    }
}
