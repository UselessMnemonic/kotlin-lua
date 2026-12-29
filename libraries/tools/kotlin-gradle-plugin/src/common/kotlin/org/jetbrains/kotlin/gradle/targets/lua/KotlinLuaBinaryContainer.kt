/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.gradle.targets.lua

import org.gradle.api.InvalidUserCodeException
import org.gradle.api.tasks.TaskProvider
import org.jetbrains.kotlin.gradle.dsl.KotlinLuaCompilerOptionsDefault
import org.jetbrains.kotlin.gradle.dsl.LuaTarget
import org.jetbrains.kotlin.gradle.tasks.Kotlin2LuaCompile
import org.jetbrains.kotlin.gradle.tasks.KotlinLuaLink
import org.jetbrains.kotlin.gradle.utils.lowerCamelCaseName
import org.jetbrains.kotlin.gradle.utils.newInstance

/** Named links share the main compilation and its resolved libraries (KL-051). */
internal class KotlinLuaBinaryContainer(private val target: KotlinLuaTarget) {
    fun executable(name: String, version: LuaTarget = target.compilerOptions.luaTarget.get()): TaskProvider<KotlinLuaLink> {
        if (name.isBlank() || name == "." || name == ".." || '/' in name || '\\' in name) {
            throw InvalidUserCodeException("Invalid Lua binary name '$name'.")
        }
        val luau = target.compilerOptions.luaTarget.get() == LuaTarget.LUAU
        if (luau != (version == LuaTarget.LUAU)) {
            throw InvalidUserCodeException("Lua binary '$name' cannot change the target kind of '${target.name}'.")
        }
        val project = target.project
        val main = target.compilations.getByName("main")
        val compile = project.tasks.named(main.compileKotlinTaskName, Kotlin2LuaCompile::class.java)
        compile.configure { it.outputFileName.set("main.klib") }

        val options = project.objects.newInstance<KotlinLuaCompilerOptionsDefault>()
        options.luaTarget.set(version)
        options.luaTarget.finalizeValue()
        val taskName = lowerCamelCaseName("link", name, target.name)
        val output = project.layout.buildDirectory.dir("bin/${target.name}/$name")
        return project.tasks.register(taskName, KotlinLuaLink::class.java, options).apply {
            configure { task ->
                task.entryModule.set(compile.flatMap { it.outputFile })
                task.libraries.from(compile.map { it.libraries })
                task.destinationDirectory.convention(output)
                task.outputFileName.convention("$name.lua")
            }
        }
    }
}
