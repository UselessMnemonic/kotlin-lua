/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.platform

/** All Lua dialects share a single platform identity. */
abstract class LuaPlatform : SimplePlatform("Lua") {
    override val oldFashionedDescription: String
        get() = "Lua"
}

fun TargetPlatform?.isLua(): Boolean = this?.singleOrNull() is LuaPlatform
