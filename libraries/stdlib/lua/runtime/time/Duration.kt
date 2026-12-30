/*
 * Copyright 2010-2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.time

import kotlin.lua.LuaQualifier
import kotlin.lua.LuaString
import kotlin.lua.decodeUtf8
import kotlin.lua.toUtf8
import kotlin.math.*

internal actual inline val durationAssertionsEnabled: Boolean get() = true

@LuaQualifier("string")
private external fun format(pattern: LuaString, value: Double): LuaString

internal actual fun formatToExactDecimals(value: Double, decimals: Int): String {
    val scale = 10.0.pow(decimals)
    val rounded = round(abs(value) * scale) / scale * sign(value)
    return format("%.${decimals}f".toUtf8(), rounded).decodeUtf8()
}
