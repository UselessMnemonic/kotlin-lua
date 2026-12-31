/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.lua.internal

import kotlin.internal.UsedFromCompilerGeneratedCode
import kotlin.lua.LuaString

// The common non-JVM helper uses null for a repeated failure. Lua can throw nil
// on the first attempt, so the guard supplies that state separately.
@UsedFromCompilerGeneratedCode
internal fun staticInitializationFailure(reason: Any?, repeated: Boolean, className: LuaString?): Nothing {
    if (repeated) {
        val owner = if (className == null) "file" else "class " + stringFromUtf8(className)
        throw NoClassDefFoundError("Could not initialize " + owner)
    }
    if (reason is Error) throw reason
    throw ExceptionInInitializerError(uncheckedCause(reason))
}

// Preserve the native payload even when it is not a Kotlin Throwable.
@Suppress("UNCHECKED_CAST")
private fun <T> uncheckedCause(reason: Any?): T = reason as T
