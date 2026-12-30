/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.time

/** Elapsed seconds from an arbitrary fixed origin in the current Lua interpreter. */
internal expect object PlatformTimeSource {
    fun elapsedSeconds(): Double
}
