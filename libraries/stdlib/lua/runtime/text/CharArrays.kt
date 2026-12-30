/*
 * Copyright 2010-2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.text

import kotlin.lua.LuaString
import kotlin.lua.internal.*

private fun checkBounds(startIndex: Int, endIndex: Int, size: Int) {
    if (startIndex < 0 || endIndex > size) throw IndexOutOfBoundsException()
    if (startIndex > endIndex) throw IllegalArgumentException()
}

@SinceKotlin("1.4")
public actual fun CharArray.concatToString(): String = concatToString(0, size)

@SinceKotlin("1.4")
@Suppress("ACTUAL_FUNCTION_WITH_DEFAULT_ARGUMENTS")
public actual fun CharArray.concatToString(startIndex: Int = 0, endIndex: Int = this.size): String {
    checkBounds(startIndex, endIndex, size)
    if (startIndex == endIndex) return ""
    var wide = false
    for (i in startIndex until endIndex) {
        if (this[i].code >= 128) {
            wide = true
            break
        }
    }
    val count = endIndex - startIndex
    val parts = arrayOfNulls<LuaString>(count)
    for (i in 0 until count) {
        val unit = this[startIndex + i].code
        parts[i] = if (wide) char(unit % 256, unit ushr 8) else char(unit)
    }
    return String(concat(parts, "".bytes, 1, count), wide)
}

@SinceKotlin("1.4")
public actual fun String.toCharArray(): CharArray = toCharArray(0, length)

@SinceKotlin("1.4")
@Suppress("ACTUAL_FUNCTION_WITH_DEFAULT_ARGUMENTS")
public actual fun String.toCharArray(startIndex: Int = 0, endIndex: Int = length): CharArray {
    checkBounds(startIndex, endIndex, length)
    return toCharArray(CharArray(endIndex - startIndex), 0, startIndex, endIndex)
}

@SinceKotlin("2.0")
@Suppress("ACTUAL_FUNCTION_WITH_DEFAULT_ARGUMENTS")
@IgnorableReturnValue
public actual fun String.toCharArray(
    destination: CharArray, destinationOffset: Int = 0, startIndex: Int = 0, endIndex: Int = length,
): CharArray {
    checkBounds(startIndex, endIndex, length)
    val count = endIndex - startIndex
    if (destinationOffset < 0 || destinationOffset > destination.size - count) throw IndexOutOfBoundsException()
    for (i in 0 until count) destination[destinationOffset + i] = codeUnit(startIndex + i).toChar()
    return destination
}

/**
 * Converts the characters in the specified array to a string.
 */
@SinceKotlin("1.2")
@Deprecated("Use CharArray.concatToString() instead", ReplaceWith("chars.concatToString()"))
@DeprecatedSinceKotlin(warningSince = "1.4", errorSince = "1.5")
public actual fun String(chars: CharArray): String =
    chars.concatToString()

/**
 * Converts the characters from a portion of the specified array to a string.
 *
 * @throws IndexOutOfBoundsException if either [offset] or [length] are less than zero
 * or `offset + length` is out of [chars] array bounds.
 */
@SinceKotlin("1.2")
@Deprecated("Use CharArray.concatToString(startIndex, endIndex) instead", ReplaceWith("chars.concatToString(offset, offset + length)"))
@DeprecatedSinceKotlin(warningSince = "1.4", errorSince = "1.5")
public actual fun String(chars: CharArray, offset: Int, length: Int): String {
    if (offset < 0 || length < 0 || offset > chars.size - length) throw IndexOutOfBoundsException()
    return chars.concatToString(offset, offset + length)
}
