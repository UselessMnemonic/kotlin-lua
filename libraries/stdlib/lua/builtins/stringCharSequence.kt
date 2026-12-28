/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.lua.internal

import kotlin.lua.LuaQualifier
import kotlin.lua.LuaString

@PublishedApi
internal fun stringFromWtf8(bytes: LuaString): String = String(bytes)

@PublishedApi
internal fun stringBytes(value: String): LuaString = value.bytes

@LuaQualifier("string")
private external fun sub(bytes: LuaString, first: Int, last: Int): LuaString

@PublishedApi
internal fun stringLength(value: String): Int = value.length

@PublishedApi
internal fun stringGet(value: String, index: Int): Char = value[index]

@PublishedApi
internal fun stringSubSequence(value: String, startIndex: Int, endIndex: Int): CharSequence =
    value.subSequence(startIndex, endIndex)

internal fun wtf8SubSequence(bytes: LuaString, startIndex: Int, endIndex: Int): LuaString {
    if (startIndex < 0 || endIndex < startIndex) throw IndexOutOfBoundsException()
    val size = byteLength(bytes)
    var position = 0
    var index = 0
    var startByte = 0
    var prefix: LuaString? = null
    while (index < endIndex) {
        if (position >= size) throw IndexOutOfBoundsException()
        if (index == startIndex) startByte = position
        val width = wtf8SequenceSize(bytes, position)
        if (width == 4) {
            // A UTF-16 cut inside a supplementary character leaves a lone surrogate.
            index++
            if (index == endIndex) {
                if (startIndex == endIndex) return sub(bytes, 1, 0)
                val high = wtf8CodeUnitAt(bytes, 0, startByte = position)
                val middle = sub(bytes, startByte + 1, position)
                val result = if (prefix == null) middle else rawConcat(prefix, middle)
                return rawConcat(result, wtf8Char(high))
            }
            if (index == startIndex) {
                prefix = wtf8Char(wtf8CodeUnitAt(bytes, 1, startByte = position))
                startByte = position + width
            }
        }
        position += width
        index++
    }
    if (startIndex == endIndex) return sub(bytes, 1, 0)
    // Lua string.sub takes one-based inclusive bounds.
    val middle = sub(bytes, startByte + 1, position)
    return if (prefix == null) middle else rawConcat(prefix, middle)
}
