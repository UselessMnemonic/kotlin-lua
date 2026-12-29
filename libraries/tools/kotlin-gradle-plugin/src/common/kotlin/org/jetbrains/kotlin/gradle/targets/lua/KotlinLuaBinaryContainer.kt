/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.gradle.targets.lua

import org.gradle.api.Action
import org.gradle.api.DomainObjectSet
import org.gradle.api.InvalidUserCodeException
import org.gradle.api.Named
import org.gradle.api.Task
import org.gradle.api.tasks.TaskProvider
import org.gradle.language.base.plugins.LifecycleBasePlugin
import org.jetbrains.kotlin.gradle.dsl.HasConfigurableKotlinCompilerOptions
import org.jetbrains.kotlin.gradle.dsl.KotlinGradlePluginPublicDsl
import org.jetbrains.kotlin.gradle.dsl.KotlinLuaCompilerOptions
import org.jetbrains.kotlin.gradle.dsl.KotlinLuaCompilerOptionsDefault
import org.jetbrains.kotlin.gradle.dsl.KotlinLuaCompilerOptionsHelper
import org.jetbrains.kotlin.gradle.dsl.LuaTarget
import org.jetbrains.kotlin.gradle.tasks.Kotlin2LuaCompile
import org.jetbrains.kotlin.gradle.tasks.KotlinLuaLink
import org.jetbrains.kotlin.gradle.utils.lowerCamelCaseName
import org.jetbrains.kotlin.gradle.utils.newInstance

/** Backend settings for one executable linked from the main KLIB. */
@KotlinGradlePluginPublicDsl
class KotlinLuaBinary internal constructor(
    private val name: String,
    override val compilerOptions: KotlinLuaCompilerOptions,
    val linkTaskProvider: TaskProvider<out Task>,
) : Named, HasConfigurableKotlinCompilerOptions<KotlinLuaCompilerOptions> {
    override fun getName(): String = name
}

/** Named links share the main compilation and its resolved libraries (KL-051). */
@KotlinGradlePluginPublicDsl
class KotlinLuaBinaryContainer internal constructor(
    private val target: KotlinLuaTarget,
) : DomainObjectSet<KotlinLuaBinary> by target.project.objects.domainObjectSet(KotlinLuaBinary::class.java) {
    fun executable(name: String): KotlinLuaBinary = executable(name) {}

    fun executable(name: String, configure: Action<KotlinLuaBinary>): KotlinLuaBinary =
        executable(name) { configure.execute(this) }

    fun executable(name: String, configure: KotlinLuaBinary.() -> Unit): KotlinLuaBinary {
        if (name.isBlank() || name == "." || name == ".." || '/' in name || '\\' in name) {
            throw InvalidUserCodeException("Invalid Lua binary name '$name'.")
        }
        val project = target.project
        val main = target.compilations.getByName("main")
        val compile = project.tasks.named(main.compileKotlinTaskName, Kotlin2LuaCompile::class.java)
        compile.configure { it.outputFileName.set("main.klib") }

        val options = project.objects.newInstance<KotlinLuaCompilerOptionsDefault>()
        KotlinLuaCompilerOptionsHelper.syncOptionsAsConvention(target.compilerOptions, options)
        val taskName = lowerCamelCaseName("link", name, target.name)
        val output = project.layout.buildDirectory.dir("bin/${target.name}/$name")
        val link = project.tasks.register(taskName, KotlinLuaLink::class.java, options).apply {
            configure { task ->
                task.entryModule.set(compile.flatMap { it.outputFile })
                task.libraries.from(compile.map { it.libraries })
                task.destinationDirectory.convention(output)
                task.outputFileName.convention("$name.lua")
            }
        }
        val binary = KotlinLuaBinary(name, options, link).apply(configure)
        options.luaTarget.finalizeValue()
        val luau = target.compilerOptions.luaTarget.get() == LuaTarget.LUAU
        if (luau != (options.luaTarget.get() == LuaTarget.LUAU)) {
            throw InvalidUserCodeException("Lua binary '$name' cannot change the target kind of '${target.name}'.")
        }
        project.tasks.named(LifecycleBasePlugin.ASSEMBLE_TASK_NAME).configure { it.dependsOn(link) }
        add(binary)
        return binary
    }
}
