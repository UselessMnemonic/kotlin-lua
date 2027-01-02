/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.gradle.targets.lua.testing

import org.gradle.language.base.plugins.LifecycleBasePlugin
import org.jetbrains.kotlin.gradle.dsl.LuaTarget
import org.jetbrains.kotlin.gradle.plugin.CompilationExecutionSource
import org.jetbrains.kotlin.gradle.plugin.KotlinCompilation
import org.jetbrains.kotlin.gradle.plugin.KotlinTarget
import org.jetbrains.kotlin.gradle.targets.KotlinTestRunFactory
import org.jetbrains.kotlin.gradle.targets.lua.KotlinLuaTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinLuaLink
import org.jetbrains.kotlin.gradle.tasks.configuration.KotlinLuaLinkConfig
import org.jetbrains.kotlin.gradle.tasks.registerTask
import org.jetbrains.kotlin.gradle.testing.KotlinTaskTestRun
import org.jetbrains.kotlin.gradle.testing.internal.configureConventions
import org.jetbrains.kotlin.gradle.testing.internal.kotlinTestRegistry
import org.jetbrains.kotlin.gradle.testing.testTaskName
import org.jetbrains.kotlin.gradle.utils.lowerCamelCaseName

class LuaCompilationExecutionSource internal constructor(
    override val compilation: KotlinCompilation<*>,
) : CompilationExecutionSource<KotlinCompilation<*>>

class KotlinLuaTestRun internal constructor(
    name: String,
    target: KotlinTarget,
    override val executionSource: LuaCompilationExecutionSource,
) : KotlinTaskTestRun<LuaCompilationExecutionSource, KotlinLuaTest>(name, target)

internal class KotlinLuaTestRunFactory(private val target: KotlinLuaTarget) : KotlinTestRunFactory<KotlinLuaTestRun> {
    private val test = target.compilations.getByName(KotlinCompilation.TEST_COMPILATION_NAME)
    private val entry = test.compileTaskProvider.flatMap { it.outputFile }
    private val link = target.project.registerTask(
        lowerCamelCaseName("linkTestKotlin", target.name),
        KotlinLuaLink::class.java,
        listOf(test.options),
    ) { task ->
        task.destinationDirectory.convention(target.project.layout.buildDirectory.dir("lua/${target.name}/testExecutable"))
        task.outputFileName.convention("tests.lua")
        val testKlib = entry
        task.onlyIf { testKlib.get().asFile.isFile }
    }.also { KotlinLuaLinkConfig(test).execute(it) }

    override fun create(name: String): KotlinLuaTestRun {
        val project = target.project
        val run = KotlinLuaTestRun(name, target, LuaCompilationExecutionSource(test))
        val dialect = test.options.luaTarget.get()
        val interpreter = when (dialect) {
            LuaTarget.LUA_5_1 -> "lua5.1"
            LuaTarget.LUA_5_3 -> "lua5.3"
            LuaTarget.LUAU -> "luau"
        }
        val executable = project.providers.systemProperty("lua.test.$interpreter").orElse(interpreter)
        val testKlib = entry
        run.executionTask = project.registerTask<KotlinLuaTest>(run.testTaskName) { task ->
            task.group = LifecycleBasePlugin.VERIFICATION_GROUP
            task.description = "Executes the $name test run for target ${target.name}."
            task.targetName = target.name
            task.script.set(link.flatMap { it.outputFile })
            task.executable.convention(executable)
            task.luaTarget.set(dialect)
            // A skipped link can leave a previous script behind when the last test source is removed.
            task.onlyIf { testKlib.get().asFile.isFile }
            task.configureConventions()
        }
        project.kotlinTestRegistry.registerTestTask(run.executionTask)
        return run
    }
}
