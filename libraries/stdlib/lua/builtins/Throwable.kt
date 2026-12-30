/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin

import kotlin.lua.LuaName
import kotlin.lua.LuaQualifier
import kotlin.lua.LuaString
import kotlin.lua.decodeUtf8

private external val debug: dynamic

@LuaQualifier("debug")
@LuaName("traceback")
private external val nativeTraceback: (() -> LuaString)?

/** The base class for all errors and exceptions. */
public actual open class Throwable public actual constructor(
    public actual open val message: String?,
    public actual open val cause: Throwable?,
) {
    internal var suppressedExceptionsList: MutableList<Throwable>? = null

    public actual constructor(message: String?) : this(message, null)
    public actual constructor(cause: Throwable?) : this(cause?.toString(), cause)
    public actual constructor() : this(null, null)

    // Sandboxed implementations can omit the debug library or its traceback function.
    private val trace = if (debug == null) null else nativeTraceback?.invoke()
    internal val stack: String get() = trace?.decodeUtf8() ?: ""

    public override fun toString(): String {
        val name = this::class.simpleName ?: "Throwable"
        val detail = message
        return if (detail == null) name else "$name: $detail"
    }
}
