/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.gradle.targets.lua.testing

import org.gradle.api.GradleException
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.model.ObjectFactory
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.process.ExecOperations
import org.gradle.work.DisableCachingByDefault
import org.jetbrains.kotlin.gradle.internal.testing.TCServiceMessagesClientSettings
import org.jetbrains.kotlin.gradle.internal.testing.TCServiceMessagesTestExecutionSpec
import org.jetbrains.kotlin.gradle.tasks.KotlinTest
import org.jetbrains.kotlin.gradle.utils.processes.ProcessLaunchOptions.Companion.processLaunchOptions
import javax.inject.Inject

@DisableCachingByDefault(because = "The Lua interpreter is supplied externally")
internal abstract class KotlinLuaTest @Inject constructor(
    objects: ObjectFactory,
    execOperations: ExecOperations,
) : KotlinTest(execOperations) {
    @get:Input
    abstract val executable: Property<String>

    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val script: RegularFileProperty

    private val processOptions = objects.processLaunchOptions {
        workingDir.set(project.layout.projectDirectory)
        executable.set(this@KotlinLuaTest.executable)
    }

    override fun createTestExecutionSpec(): TCServiceMessagesTestExecutionSpec {
        if (includePatterns.isNotEmpty() || excludePatterns.isNotEmpty()) {
            throw GradleException("Kotlin/Lua does not yet support test filters.")
        }
        return TCServiceMessagesTestExecutionSpec(
            processLaunchOptions = processOptions,
            processArgs = listOf(script.get().asFile.absolutePath),
            checkExitCode = true,
            clientSettings = TCServiceMessagesClientSettings(name, testNameSuffix = targetName, prependSuiteName = true),
        )
    }
}
