/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.gradle.plugin.mpp.compilationImpl.factory

import org.jetbrains.kotlin.gradle.dsl.*
import org.jetbrains.kotlin.gradle.plugin.*
import org.jetbrains.kotlin.gradle.utils.newInstance

internal object KotlinLuaCompilerOptionsFactory : KotlinCompilationImplFactory.KotlinCompilerOptionsFactory {
    override fun create(target: KotlinTarget, compilationName: String): KotlinCompilationImplFactory.KotlinCompilerOptionsFactory.Options {
        @Suppress("TYPEALIAS_EXPANSION_DEPRECATION_ERROR")
        val compilerOptions = object : DeprecatedHasCompilerOptions<KotlinLuaCompilerOptions> {
            override val options: KotlinLuaCompilerOptions = target.project.objects.newInstance<KotlinLuaCompilerOptionsDefault>()
        }

        @Suppress("DEPRECATION_ERROR")
        val kotlinOptions = object : KotlinCommonOptions {
            @Deprecated(KOTLIN_OPTIONS_DEPRECATION_MESSAGE, level = DeprecationLevel.ERROR)
            override val options: KotlinLuaCompilerOptions
                get() = compilerOptions.options
        }
        return KotlinCompilationImplFactory.KotlinCompilerOptionsFactory.Options(compilerOptions, kotlinOptions)
    }
}
