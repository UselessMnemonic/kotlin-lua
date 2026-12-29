/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.gradle.dsl

import org.gradle.api.Action
import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.targets.lua.dsl.KotlinLuaTargetDsl

@KotlinGradlePluginPublicDsl
interface KotlinTargetContainerWithLuaPresetFunctions : KotlinTargetContainerWithPresetFunctions {
    @ExperimentalKotlinGradlePluginApi
    fun lua(name: String = "lua", configure: KotlinLuaTargetDsl.() -> Unit = {}): KotlinLuaTargetDsl

    @ExperimentalKotlinGradlePluginApi
    fun lua() = lua {}

    @ExperimentalKotlinGradlePluginApi
    fun lua(name: String) = lua(name) {}

    @ExperimentalKotlinGradlePluginApi
    fun lua(name: String, configure: Action<KotlinLuaTargetDsl>) = lua(name) { configure.execute(this) }

    @ExperimentalKotlinGradlePluginApi
    fun lua(configure: Action<KotlinLuaTargetDsl>) = lua { configure.execute(this) }

    @ExperimentalKotlinGradlePluginApi
    fun luau(name: String = "luau", configure: KotlinLuaTargetDsl.() -> Unit = {}): KotlinLuaTargetDsl

    @ExperimentalKotlinGradlePluginApi
    fun luau() = luau {}

    @ExperimentalKotlinGradlePluginApi
    fun luau(name: String) = luau(name) {}

    @ExperimentalKotlinGradlePluginApi
    fun luau(name: String, configure: Action<KotlinLuaTargetDsl>) = luau(name) { configure.execute(this) }

    @ExperimentalKotlinGradlePluginApi
    fun luau(configure: Action<KotlinLuaTargetDsl>) = luau { configure.execute(this) }
}
