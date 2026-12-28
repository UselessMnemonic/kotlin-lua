/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.lua.internal

import kotlin.lua.LuaName
import kotlin.lua.LuaQualifier
import kotlin.lua.LuaString

@LuaQualifier("string")
@LuaName("len")
internal external fun byteLength(bytes: LuaString): Int

@LuaQualifier("string")
internal external fun byte(bytes: LuaString, position: Int): Int

// Positions passed to string.byte are one-based. Kotlin indices count UTF-16 code units from zero.
private fun sequenceSize(first: Int): Int = when {
    first < 0x80 -> 1
    first < 0xE0 -> 2
    first < 0xF0 -> 3
    else -> 4
}

@PublishedApi
internal fun checkedWtf8(bytes: LuaString): LuaString {
    if (!isCanonicalWtf8(bytes)) throw IllegalArgumentException("Invalid WTF-8")
    return bytes
}

private fun isCanonicalWtf8(bytes: LuaString): Boolean {
    val size = byteLength(bytes)
    var position = 0
    var previousHighSurrogate = false
    while (position < size) {
        val first = byte(bytes, position + 1)
        val width = sequenceSize(first)
        if (width == 1) {
            previousHighSurrogate = false
        } else {
            if (first < 0xC2 || first > 0xF4 || size - position < width) return false
            val second = byte(bytes, position + 2)
            if (second < 0x80 || second > 0xBF) return false
            // Exclude overlong encodings and code points above U+10FFFF.
            if (first == 0xE0 && second < 0xA0) return false
            if (first == 0xF0 && second < 0x90) return false
            if (first == 0xF4 && second > 0x8F) return false
            // WTF-8 allows isolated surrogates. Adjacent high and low surrogates must use one scalar.
            if (previousHighSurrogate && first == 0xED && second >= 0xB0) return false
            previousHighSurrogate = first == 0xED && second >= 0xA0 && second < 0xB0
            var offset = 2
            while (offset < width) {
                val continuation = byte(bytes, position + offset + 1)
                if (continuation < 0x80 || continuation > 0xBF) return false
                offset++
            }
        }
        position += width
    }
    return true
}

// These operations require canonical WTF-8 storage. Arbitrary native bytes need validation before use.
internal fun wtf8SequenceSize(bytes: LuaString, byteIndex: Int): Int = sequenceSize(byte(bytes, byteIndex + 1))

internal fun wtf8Length(bytes: LuaString): Int {
    val size = byteLength(bytes)
    var position = 0
    var length = 0
    while (position < size) {
        val width = wtf8SequenceSize(bytes, position)
        length += if (width == 4) 2 else 1
        position += width
    }
    return length
}

// startByte must be a sequence boundary. The index is relative to that boundary.
internal fun wtf8CodeUnitAt(bytes: LuaString, index: Int, startByte: Int = 0): Char {
    if (index < 0) throw IndexOutOfBoundsException()
    val size = byteLength(bytes)
    var position = startByte
    var remaining = index
    while (position < size) {
        val first = byte(bytes, position + 1)
        val width = sequenceSize(first)
        val units = if (width == 4) 2 else 1
        if (remaining < units) {
            if (width == 1) return first.toChar()
            val prefix = if (width == 2) 0xC0 else if (width == 3) 0xE0 else 0xF0
            var codePoint = first - prefix
            var offset = 1
            while (offset < width) {
                codePoint = codePoint * 64 + (byte(bytes, position + offset + 1) - 0x80)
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

internal external fun rawConcat(left: LuaString, right: LuaString): LuaString

@LuaQualifier("string")
private external fun sub(bytes: LuaString, start: Int, end: Int): LuaString

@LuaQualifier("string")
private external fun char(first: Int, second: Int, third: Int, fourth: Int): LuaString

@LuaQualifier("string")
private external fun find(bytes: LuaString, pattern: LuaString): Int?

@LuaQualifier("string")
private external fun gsub(bytes: LuaString, pattern: LuaString, replacement: LuaString): LuaString

@LuaQualifier("string")
private external fun char(byte: Int): LuaString

@LuaQualifier("string")
private external fun char(a: Int, b: Int, c: Int, d: Int, e: Int, f: Int, g: Int): LuaString

internal fun wtf8ToUtf8(bytes: LuaString): LuaString {
    // A literal search avoids the pattern engine for ordinary text.
    if (find(bytes, char(0xED)) == null) return bytes
    // In canonical storage only ED A0..BF 80..BF encodes an isolated surrogate.
    // The third byte is always a continuation byte, so a single wildcard suffices.
    val surrogate = char(0xED, '['.code, 0xA0, '-'.code, 0xBF, ']'.code, '.'.code)
    return gsub(bytes, surrogate, wtf8Char('\uFFFD'))
}

// Canonical WTF-8 can only change at the join, when a high and low surrogate meet.
@PublishedApi
internal fun wtf8Concat(left: LuaString, right: LuaString): LuaString {
    val leftSize = byteLength(left)
    if (leftSize == 0) return right
    val rightSize = byteLength(right)
    if (rightSize == 0) return left
    if (leftSize < 3 || rightSize < 3 || byte(left, leftSize - 2) != 0xED || byte(right, 1) != 0xED) {
        return rawConcat(left, right)
    }

    val high = wtf8CodeUnitAt(left, 0, leftSize - 3).code
    val low = wtf8CodeUnitAt(right, 0).code
    if (high < 0xD800 || high > 0xDBFF || low < 0xDC00 || low > 0xDFFF) return rawConcat(left, right)

    val codePoint = 0x10000 + (high - 0xD800) * 1024 + (low - 0xDC00)
    val pair = char(
        0xF0 + (codePoint ushr 18),
        0x80 + (codePoint ushr 12) % 64,
        0x80 + (codePoint ushr 6) % 64,
        0x80 + codePoint % 64,
    )
    return rawConcat(rawConcat(sub(left, 1, leftSize - 3), pair), sub(right, 4, rightSize))
}
