/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.gradle.targets.lua.testing

import org.gradle.api.file.RegularFileProperty
import org.gradle.api.internal.tasks.testing.TestExecutionSpec
import org.gradle.api.model.ObjectFactory
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.process.ExecOperations
import org.gradle.work.DisableCachingByDefault
import org.jetbrains.kotlin.gradle.dsl.LuaTarget
import org.jetbrains.kotlin.gradle.internal.testing.TCServiceMessagesClientSettings
import org.jetbrains.kotlin.gradle.internal.testing.TCServiceMessagesTestExecutionSpec
import org.jetbrains.kotlin.gradle.tasks.KotlinTest
import org.jetbrains.kotlin.gradle.utils.processes.ProcessLaunchOptions.Companion.processLaunchOptions
import javax.inject.Inject

@DisableCachingByDefault(because = "The Lua interpreter is supplied externally")
abstract class KotlinLuaTest @Inject internal constructor(
    objects: ObjectFactory,
    execOperations: ExecOperations,
) : KotlinTest(execOperations) {
    @get:Input
    abstract val executable: Property<String>

    @get:Input
    abstract val luaTarget: Property<LuaTarget>

    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val script: RegularFileProperty

    private val processOptions = objects.processLaunchOptions {
        workingDir.set(project.layout.projectDirectory)
        executable.set(this@KotlinLuaTest.executable)
    }

    internal fun testArguments(): List<String> = buildList {
        add(script.get().asFile.absolutePath)
        // Luau consumes arguments after the script as interpreter flags until -a.
        if (luaTarget.get() == LuaTarget.LUAU && (includePatterns.isNotEmpty() || excludePatterns.isNotEmpty())) add("-a")
        includePatterns.mapTo(this) { "--include=$it" }
        excludePatterns.mapTo(this) { "--exclude=$it" }
    }

    override fun createTestExecutionSpec(): TestExecutionSpec {
        return TCServiceMessagesTestExecutionSpec(
            processLaunchOptions = processOptions,
            processArgs = testArguments(),
            checkExitCode = true,
            clientSettings = TCServiceMessagesClientSettings(name, testNameSuffix = targetName, prependSuiteName = true),
        )
    }
}
