/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.gradle.targets.lua.testing

import org.gradle.language.base.plugins.LifecycleBasePlugin
import org.jetbrains.kotlin.gradle.dsl.LuaTarget
import org.jetbrains.kotlin.gradle.plugin.KotlinCompilation
import org.jetbrains.kotlin.gradle.targets.lua.KotlinLuaTarget
import org.jetbrains.kotlin.gradle.tasks.Kotlin2LuaCompile
import org.jetbrains.kotlin.gradle.tasks.KotlinLuaLink
import org.jetbrains.kotlin.gradle.tasks.registerTask
import org.jetbrains.kotlin.gradle.testing.internal.configureConventions
import org.jetbrains.kotlin.gradle.testing.internal.kotlinTestRegistry
import org.jetbrains.kotlin.gradle.utils.lowerCamelCaseName

internal fun KotlinLuaTarget.registerTestTasks() {
    val test = compilations.getByName(KotlinCompilation.TEST_COMPILATION_NAME)
    val compile = project.tasks.named(test.compileKotlinTaskName, Kotlin2LuaCompile::class.java)
    val entry = compile.flatMap { it.outputFile }
    val output = project.layout.buildDirectory.dir("lua/$name/testExecutable")
    val link = project.registerTask(
        lowerCamelCaseName("linkTestKotlin", name),
        KotlinLuaLink::class.java,
        listOf(test.options),
    ) { task ->
        task.entryModule.set(entry)
        task.libraries.from(compile.map { it.libraries })
        task.destinationDirectory.convention(output)
        task.outputFileName.convention("tests.lua")
        task.onlyIf { entry.get().asFile.isFile }
    }

    val dialect = requireNotNull(test.options.luaTarget.get())
    val interpreter = when (dialect) {
        LuaTarget.LUA_5_1 -> "lua5.1"
        LuaTarget.LUA_5_3 -> "lua5.3"
        LuaTarget.LUAU -> "luau"
    }
    val executable = project.providers.systemProperty("lua.test.$interpreter").orElse(interpreter)
    val run = project.registerTask<KotlinLuaTest>(lowerCamelCaseName(name, "test")) { task ->
        task.group = LifecycleBasePlugin.VERIFICATION_GROUP
        task.description = "Executes Kotlin/Lua unit tests for target $name."
        task.targetName = name
        task.script.set(link.flatMap { it.outputFile })
        task.executable.convention(executable)
        task.luaTarget.set(dialect)
        // A skipped link can leave a previous script behind when the last test source is removed.
        task.onlyIf { entry.get().asFile.isFile }
        task.configureConventions()
    }
    project.kotlinTestRegistry.registerTestTask(run)
}
