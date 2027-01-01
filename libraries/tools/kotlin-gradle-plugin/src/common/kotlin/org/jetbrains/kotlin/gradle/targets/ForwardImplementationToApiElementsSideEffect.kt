/*
 * Copyright 2010-2023 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.gradle.targets

import org.jetbrains.kotlin.gradle.plugin.KotlinCompilation
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget
import org.jetbrains.kotlin.gradle.plugin.mpp.legacyImplementationConfigurationName
import org.jetbrains.kotlin.gradle.targets.lua.KotlinLuaTarget

/** Native and Lua need the full transitive KLIB graph on the compile classpath for linking. */
internal val ForwardImplementationToApiElementsSideEffect = KotlinTargetSideEffect { target ->
    if (target !is KotlinNativeTarget && target !is KotlinLuaTarget) return@KotlinTargetSideEffect
    val configurations = target.project.configurations
    val mainCompilation = target.compilations.getByName(KotlinCompilation.MAIN_COMPILATION_NAME)
    configurations.getByName(target.apiElementsConfigurationName).apply {
        extendsFrom(configurations.getByName(mainCompilation.legacyImplementationConfigurationName))
    }
}
