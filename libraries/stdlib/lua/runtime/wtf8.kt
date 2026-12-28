/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.lua.internal

import kotlin.lua.LuaQualifier
import kotlin.lua.LuaString

@LuaQualifier("string")
private external fun len(bytes: LuaString): Int

@LuaQualifier("string")
private external fun byte(bytes: LuaString, position: Int): Int

// Both operations require canonical WTF-8 storage. Arbitrary native bytes need validation before use.
// Positions passed to string.byte are one-based. Kotlin indices count UTF-16 code units from zero.
private fun sequenceSize(first: Int): Int = when {
    first < 0x80 -> 1
    first < 0xE0 -> 2
    first < 0xF0 -> 3
    else -> 4
}

internal fun wtf8Length(bytes: LuaString): Int {
    val size = len(bytes)
    var position = 1
    var length = 0
    while (position <= size) {
        val width = sequenceSize(byte(bytes, position))
        length += if (width == 4) 2 else 1
        position += width
    }
    return length
}

internal fun wtf8CodeUnitAt(bytes: LuaString, index: Int): Char {
    if (index < 0) throw IndexOutOfBoundsException()
    val size = len(bytes)
    var position = 1
    var remaining = index
    while (position <= size) {
        val first = byte(bytes, position)
        val width = sequenceSize(first)
        val units = if (width == 4) 2 else 1
        if (remaining < units) {
            if (width == 1) return first.toChar()
            val prefix = if (width == 2) 0xC0 else if (width == 3) 0xE0 else 0xF0
            var codePoint = first - prefix
            var offset = 1
            while (offset < width) {
                codePoint = codePoint * 64 + (byte(bytes, position + offset) - 0x80)
                offset++
            }
            // Three-byte surrogate sequences already represent a single code unit.
            if (width != 4) return codePoint.toChar()
            val payload = codePoint - 0x10000
            val unit = if (remaining == 0) 0xD800 + (payload ushr 10) else 0xDC00 + (payload % 1024)
            return unit.toChar()
        }
        remaining -= units
        position += width
    }
    throw IndexOutOfBoundsException()
}
