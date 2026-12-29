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

@LuaQualifier("string")
internal external fun char(first: Int): LuaString

@LuaQualifier("string")
internal external fun char(first: Int, second: Int): LuaString

@LuaQualifier("string")
internal external fun char(first: Int, second: Int, third: Int): LuaString

@LuaQualifier("string")
internal external fun char(first: Int, second: Int, third: Int, fourth: Int): LuaString

@LuaQualifier("table")
internal external fun concat(parts: Array<LuaString?>, separator: LuaString, start: Int, end: Int): LuaString

// Encoding and decoding fill a dense prefix. Pass its exact one-based bounds to Lua.
internal fun encodeUtf8(text: String): LuaString {
    val size = text.length
    val parts = arrayOfNulls<LuaString>(size)
    var count = 0
    var index = 0
    while (index < size) {
        var code = text.codeUnit(index++)
        if (code >= 0xD800 && code <= 0xDFFF) {
            val next = if (code < 0xDC00 && index < size) text.codeUnit(index) else 0
            if (next >= 0xDC00 && next <= 0xDFFF) {
                code = 0x10000 + (code - 0xD800) * 1024 + (next - 0xDC00)
                index++
            } else {
                code = 0xFFFD
            }
        }
        val last = 0x80 + code % 64
        parts[count++] = when {
            code < 0x80 -> char(code)
            code < 0x800 -> char(0xC0 + (code ushr 6), last)
            code < 0x10000 -> char(0xE0 + (code ushr 12), 0x80 + (code ushr 6) % 64, last)
            else -> char(0xF0 + (code ushr 18), 0x80 + (code ushr 12) % 64, 0x80 + (code ushr 6) % 64, last)
        }
    }
    return concat(parts, sub(text.bytes, 1, 0), 1, count)
}

@LuaQualifier("string")
private external fun find(bytes: LuaString, pattern: LuaString): Int?

@PublishedApi
internal fun stringFromUtf8(bytes: LuaString): String {
    // A byte in the range 80..FF requires decoding. Lua patterns are byte-oriented.
    val nonAscii = rawConcat(char('['.code, 0x80, '-'.code), char(0xFF, ']'.code))
    if (find(bytes, nonAscii) == null) return String(bytes, false)
    val size = byteLength(bytes)
    val parts = arrayOfNulls<LuaString>(size)
    var count = 0
    var position = 0
    while (position < size) {
        val first = byte(bytes, ++position)
        val width = when {
            first < 0x80 -> 1
            first < 0xC2 || first > 0xF4 -> throw IllegalArgumentException("Invalid UTF-8")
            first < 0xE0 -> 2
            first < 0xF0 -> 3
            else -> 4
        }
        if (width - 1 > size - position) throw IllegalArgumentException("Truncated UTF-8")
        var code = if (width == 1) first else first % (128 ushr width)
        var offset = 1
        while (offset < width) {
            val next = byte(bytes, ++position)
            if (next < 0x80 || next > 0xBF) throw IllegalArgumentException("Invalid UTF-8 continuation")
            code = code * 64 + next - 0x80
            offset++
        }
        if (width == 3 && code < 0x800 || width == 4 && code < 0x10000 ||
            code >= 0xD800 && code <= 0xDFFF || code > 0x10FFFF
        ) throw IllegalArgumentException("Invalid UTF-8 scalar")
        if (code >= 0x10000) {
            val payload = code - 0x10000
            val high = 0xD800 + (payload ushr 10)
            parts[count++] = char(high % 256, high ushr 8)
            code = 0xDC00 + payload % 1024
        }
        parts[count++] = char(code % 256, code ushr 8)
    }
    return String(concat(parts, sub(bytes, 1, 0), 1, count), true)
}
