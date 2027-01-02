/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.gradle.targets.lua.dsl

import org.gradle.api.Action
import org.jetbrains.kotlin.gradle.dsl.HasConfigurableKotlinCompilerOptions
import org.jetbrains.kotlin.gradle.dsl.KotlinGradlePluginPublicDsl
import org.jetbrains.kotlin.gradle.dsl.KotlinLuaCompilerOptions
import org.jetbrains.kotlin.gradle.plugin.KotlinTargetWithTests
import org.jetbrains.kotlin.gradle.plugin.mpp.HasBinaries
import org.jetbrains.kotlin.gradle.targets.lua.KotlinLuaBinaryContainer
import org.jetbrains.kotlin.gradle.targets.lua.testing.KotlinLuaTestRun
import org.jetbrains.kotlin.gradle.targets.lua.testing.LuaCompilationExecutionSource

/** One Lua source compilation shared by the target's named executables. */
@KotlinGradlePluginPublicDsl
interface KotlinLuaTargetDsl : KotlinTargetWithTests<LuaCompilationExecutionSource, KotlinLuaTestRun>,
    HasBinaries<KotlinLuaBinaryContainer>,
    HasConfigurableKotlinCompilerOptions<KotlinLuaCompilerOptions> {
    fun binaries(configure: KotlinLuaBinaryContainer.() -> Unit)
    fun binaries(configure: Action<KotlinLuaBinaryContainer>)
}
