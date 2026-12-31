/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.lua.internal

import kotlin.internal.UsedFromCompilerGeneratedCode
import kotlin.lua.LuaString

// Like kotlin.internal.staticInitializationFailure on the web backends.
// The guard rethrows foreign errors unchanged, including nil and false.
@UsedFromCompilerGeneratedCode
internal fun staticInitializationFailure(reason: Any?, repeated: Boolean, className: LuaString?) {
    if (reason !is Throwable) return
    if (repeated) {
        val owner = if (className == null) "file" else "class " + stringFromUtf8(className)
        throw NoClassDefFoundError("Could not initialize " + owner)
    }
    if (reason is Error) throw reason
    throw ExceptionInInitializerError(reason)
}
