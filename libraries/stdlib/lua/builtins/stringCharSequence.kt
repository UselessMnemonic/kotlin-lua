/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.lua.internal

import kotlin.lua.LuaQualifier
import kotlin.lua.LuaString

// During bootstrap the compiler stores Kotlin strings directly as native WTF-8 bytes.
private fun storage(value: String): LuaString {
    val bytes: dynamic = value
    return bytes
}

@LuaQualifier("string")
private external fun sub(bytes: LuaString, first: Int, last: Int): String

@PublishedApi
internal fun stringLength(value: String): Int = wtf8Length(storage(value))

@PublishedApi
internal fun stringGet(value: String, index: Int): Char = wtf8CodeUnitAt(storage(value), index)

@PublishedApi
internal fun stringSubSequence(value: String, startIndex: Int, endIndex: Int): CharSequence {
    if (startIndex < 0 || endIndex < startIndex) throw IndexOutOfBoundsException()
    val bytes = storage(value)
    val size = byteLength(bytes)
    var position = 0
    var index = 0
    var startByte = 0
    var prefix = ""
    while (index < endIndex) {
        if (position >= size) throw IndexOutOfBoundsException()
        if (index == startIndex) startByte = position
        val width = wtf8SequenceSize(bytes, position)
        if (width == 4) {
            // A UTF-16 cut inside a supplementary character leaves a lone surrogate.
            index++
            if (index == endIndex) {
                if (startIndex == endIndex) return ""
                val high = wtf8CodeUnitAt(bytes, 0, startByte = position)
                return prefix + sub(bytes, startByte + 1, position) + charToString(high)
            }
            if (index == startIndex) {
                prefix = charToString(wtf8CodeUnitAt(bytes, 1, startByte = position))
                startByte = position + width
            }
        }
        position += width
        index++
    }
    if (startIndex == endIndex) return ""
    // Lua string.sub takes one-based inclusive bounds.
    return prefix + sub(bytes, startByte + 1, position)
}
