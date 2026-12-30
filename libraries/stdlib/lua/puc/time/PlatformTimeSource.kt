/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.time

import kotlin.lua.LuaQualifier

@LuaQualifier("os")
private external fun time(): Double

@LuaQualifier("os")
private external fun difftime(t2: Double, t1: Double): Double

// PUC-Lua has no standard monotonic clock. os.clock reports process CPU time.
// Use the calendar-time fallback permitted by TimeSource.Monotonic, with
// second resolution on typical systems and subject to system clock changes.
internal actual object PlatformTimeSource {
    private val zero = time()
    actual fun elapsedSeconds(): Double = difftime(time(), zero)
    override fun toString(): String = "TimeSource(os.time())"
}
