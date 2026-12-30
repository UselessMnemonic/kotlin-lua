/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.time

import kotlin.lua.LuaQualifier

@LuaQualifier("os")
private external fun clock(): Double

// Luau's os.clock provides high-resolution elapsed time in seconds.
internal actual object PlatformTimeSource {
    private val zero = clock()
    actual fun elapsedSeconds(): Double = clock() - zero
    override fun toString(): String = "TimeSource(os.clock())"
}
