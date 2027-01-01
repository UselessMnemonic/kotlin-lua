/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.gradle.targets.lua

import org.gradle.api.tasks.TaskProvider
import org.jetbrains.kotlin.gradle.dsl.*
import org.jetbrains.kotlin.gradle.plugin.*
import org.jetbrains.kotlin.gradle.plugin.mpp.DecoratedKotlinCompilation
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinCompilationFactory
import org.jetbrains.kotlin.gradle.plugin.mpp.compilationImpl.KotlinCompilationImpl
import org.jetbrains.kotlin.gradle.plugin.mpp.compilationImpl.factory.KotlinCompilationImplFactory
import org.jetbrains.kotlin.gradle.tasks.Kotlin2LuaCompile
import org.jetbrains.kotlin.gradle.utils.newInstance

internal class KotlinLuaCompilation(
    compilation: KotlinCompilationImpl,
    val options: KotlinLuaCompilerOptions,
) : DecoratedKotlinCompilation<Any>(compilation) {
    @Suppress("UNCHECKED_CAST")
    override val compileTaskProvider: TaskProvider<Kotlin2LuaCompile>
        get() = compilation.compileTaskProvider as TaskProvider<Kotlin2LuaCompile>
}

internal class KotlinLuaCompilationFactory(
    override val target: KotlinLuaTarget,
) : KotlinCompilationFactory<KotlinLuaCompilation> {
    override val itemClass: Class<KotlinLuaCompilation> get() = KotlinLuaCompilation::class.java

    override fun create(name: String): KotlinLuaCompilation {
        val options = project.objects.newInstance<KotlinLuaCompilerOptionsDefault>()
        KotlinLuaCompilerOptionsHelper.syncOptionsAsConvention(target.compilerOptions, options)
        options.luaTarget.finalizeValue()
        val factory = KotlinCompilationImplFactory(compilerOptionsFactory = { _, _ ->
            @Suppress("TYPEALIAS_EXPANSION_DEPRECATION_ERROR")
            val compilerOptions = object : DeprecatedHasCompilerOptions<KotlinLuaCompilerOptions> {
                override val options: KotlinLuaCompilerOptions = options
            }
            @Suppress("DEPRECATION_ERROR")
            val kotlinOptions = object : KotlinCommonOptions {
                @Deprecated(KOTLIN_OPTIONS_DEPRECATION_MESSAGE, level = DeprecationLevel.ERROR)
                override val options: KotlinLuaCompilerOptions = options
            }
            KotlinCompilationImplFactory.KotlinCompilerOptionsFactory.Options(compilerOptions, kotlinOptions)
        })
        return KotlinLuaCompilation(factory.create(target, name), options)
    }
}
