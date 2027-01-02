/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.gradle.tasks

import org.gradle.api.file.FileCollection
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.model.ObjectFactory
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.workers.WorkerExecutor
import org.jetbrains.kotlin.cli.common.arguments.K2LuaCompilerArguments
import org.jetbrains.kotlin.gradle.dsl.KotlinLuaCompilerOptions
import org.jetbrains.kotlin.gradle.plugin.KotlinCompilerArgumentsProducer.CreateCompilerArgumentsContext
import javax.inject.Inject

@CacheableTask
internal abstract class KotlinLuaLink @Inject constructor(
    compilerOptions: KotlinLuaCompilerOptions,
    objectFactory: ObjectFactory,
    workerExecutor: WorkerExecutor,
) : Kotlin2LuaCompile(compilerOptions, objectFactory, workerExecutor) {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val entryModule: RegularFileProperty

    // Like KotlinJsIrLink, link from a KLIB even though the task has no source files.
    @get:Internal
    override val sources: FileCollection get() = super.sources

    init {
        disallowSourceChanges()
    }

    override fun isIncrementalCompilationEnabled(): Boolean = false

    override fun skipCondition(): Boolean = !entryModule.get().asFile.isFile

    override fun createCompilerArguments(context: CreateCompilerArgumentsContext): K2LuaCompilerArguments =
        super.createCompilerArguments(context).apply {
            includes = entryModule.get().asFile.absolutePath
        }
}
