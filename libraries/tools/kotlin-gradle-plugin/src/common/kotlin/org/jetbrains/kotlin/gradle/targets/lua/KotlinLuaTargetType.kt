/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.gradle.targets.lua

import org.jetbrains.kotlin.gradle.dsl.LuaTarget

/** The dependency graph belongs to the target. A PUC Lua version selects code generation only. */
internal enum class KotlinLuaTargetType(val targetName: String, val defaultCompilerTarget: LuaTarget) {
    LUA("lua", LuaTarget.LUA_5_1),
    LUAU("luau", LuaTarget.LUAU),
}
