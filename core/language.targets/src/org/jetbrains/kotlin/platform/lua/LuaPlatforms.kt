/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.platform.lua

import org.jetbrains.kotlin.platform.LuaPlatform
import org.jetbrains.kotlin.platform.TargetPlatform
import org.jetbrains.kotlin.platform.toTargetPlatform

object LuaPlatforms {
    object DefaultSimpleLuaPlatform : LuaPlatform()

    val defaultLuaPlatform: TargetPlatform = DefaultSimpleLuaPlatform.toTargetPlatform()
    val allLuaPlatforms: List<TargetPlatform> = listOf(defaultLuaPlatform)
}
