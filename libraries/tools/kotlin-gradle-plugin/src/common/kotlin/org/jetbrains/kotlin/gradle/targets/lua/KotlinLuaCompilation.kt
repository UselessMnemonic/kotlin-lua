/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.gradle.targets.lua

import org.gradle.api.tasks.TaskProvider
import org.jetbrains.kotlin.gradle.dsl.KotlinLuaCompilerOptions
import org.jetbrains.kotlin.gradle.plugin.mpp.DecoratedKotlinCompilation
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinCompilationFactory
import org.jetbrains.kotlin.gradle.plugin.mpp.compilationImpl.KotlinCompilationImpl
import org.jetbrains.kotlin.gradle.plugin.mpp.compilationImpl.factory.KotlinCompilationImplFactory
import org.jetbrains.kotlin.gradle.plugin.mpp.compilationImpl.factory.KotlinLuaCompilerOptionsFactory
import org.jetbrains.kotlin.gradle.tasks.Kotlin2LuaCompile

internal class KotlinLuaCompilation(
    compilation: KotlinCompilationImpl,
) : DecoratedKotlinCompilation<Any>(compilation) {
    @Suppress("DEPRECATION")
    val options: KotlinLuaCompilerOptions
        get() = compilation.compilerOptions.options as KotlinLuaCompilerOptions

    @Suppress("UNCHECKED_CAST")
    override val compileTaskProvider: TaskProvider<Kotlin2LuaCompile>
        get() = compilation.compileTaskProvider as TaskProvider<Kotlin2LuaCompile>
}

internal class KotlinLuaCompilationFactory(
    override val target: KotlinLuaTarget,
) : KotlinCompilationFactory<KotlinLuaCompilation> {
    override val itemClass: Class<KotlinLuaCompilation> get() = KotlinLuaCompilation::class.java

    private val compilationImplFactory = KotlinCompilationImplFactory(compilerOptionsFactory = KotlinLuaCompilerOptionsFactory)

    override fun create(name: String): KotlinLuaCompilation = KotlinLuaCompilation(compilationImplFactory.create(target, name))
}
