/*
 * Copyright 2010-2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.text

import kotlin.lua.LuaString
import kotlin.lua.toUtf8

private external fun tonumber(value: LuaString): Double?

public actual fun String.toDouble(): Double = toDoubleOrNull() ?: numberFormatError(this)

public actual fun String.toFloat(): Float = toDouble().toFloat()

public actual fun String.toFloatOrNull(): Float? = toDoubleOrNull()?.toFloat()

public actual fun String.toDoubleOrNull(): Double? {
    val text = trim { it <= ' ' }
    if (text.isEmpty()) return null
    when (text) {
        "NaN", "+NaN", "-NaN" -> return Double.NaN
        "Infinity", "+Infinity" -> return Double.POSITIVE_INFINITY
        "-Infinity" -> return Double.NEGATIVE_INFINITY
    }

    // Validate before crossing the native boundary. Some Lua implementations accept
    // a prefix ending at an embedded NUL, or extra spellings such as "inf".
    var end = text.length
    when (text[end - 1]) {
        'f', 'F', 'd', 'D' -> end--
    }
    var index = if (text[0] == '+' || text[0] == '-') 1 else 0
    val hex = end - index >= 2 && text[index] == '0' && (text[index + 1] == 'x' || text[index + 1] == 'X')
    if (hex) index += 2
    var hasDigit = false
    var hasPoint = false
    while (index < end) {
        val c = text[index]
        when {
            c in '0'..'9' || hex && (c in 'a'..'f' || c in 'A'..'F') -> hasDigit = true
            c == '.' && !hasPoint -> hasPoint = true
            else -> break
        }
        index++
    }
    if (!hasDigit) return null

    if (index == end) {
        if (hex) return null // A hexadecimal floating-point literal requires a binary exponent.
        // Lua 5.3 parses "-0" as integer zero. Force a floating conversion even for plain digits.
        if (!hasPoint) return tonumber((text.substring(0, end) + "e0").toUtf8())
    } else {
        val marker = text[index++]
        if (hex) {
            if (marker != 'p' && marker != 'P') return null
        } else if (marker != 'e' && marker != 'E') return null
        if (index < end && (text[index] == '+' || text[index] == '-')) index++
        if (index == end) return null
        while (index < end) {
            if (text[index++] !in '0'..'9') return null
        }
    }

    return tonumber(text.substring(0, end).toUtf8())
}
