/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.lua.internal

import kotlin.lua.LuaQualifier
import kotlin.lua.LuaString

@PublishedApi
internal fun stringLiteral(bytes: LuaString, wide: Boolean): String = String(bytes, wide)

@PublishedApi
internal fun nativeString(value: String): LuaString = value.utf8()

@LuaQualifier("string")
internal external fun sub(bytes: LuaString, first: Int, last: Int): LuaString

@LuaQualifier("string")
private external fun gsub(bytes: LuaString, pattern: LuaString, replacement: LuaString): LuaString

internal external fun rawConcat(left: LuaString, right: LuaString): LuaString

// Expand each ASCII byte to a little-endian code unit, including embedded zeros.
@PublishedApi
internal fun wideBytes(value: String): LuaString =
    if (value.wide) value.bytes else gsub(value.bytes, char('.'.code), char('%'.code, '0'.code, 0))

@PublishedApi
internal fun stringConcat(left: String, right: String): String {
    if (!left.wide && !right.wide) return String(rawConcat(left.bytes, right.bytes), false)
    return String(rawConcat(wideBytes(left), wideBytes(right)), true)
}

// A slice of a wide string can be entirely ASCII. Keep the representation
// canonical so equality can compare payloads without transcoding.
@PublishedApi
internal fun compactString(bytes: LuaString): String {
    val size = byteLength(bytes)
    var offset = 0
    while (offset < size) {
        if (byte(bytes, offset + 1) >= 128 || byte(bytes, offset + 2) != 0) return String(bytes, true)
        offset += 2
    }
    // Capture the low byte of every pair. Lua patterns match embedded zeros.
    val pair = char('('.code, '.'.code, ')'.code, '.'.code)
    return String(gsub(bytes, pair, char('%'.code, '1'.code)), false)
}

// The receiver may be a user implementation. Capture length once when constructing indices.
@PublishedApi
internal fun charSequenceLength(value: CharSequence): Int = value.length

// Only used for a numeric traversal bounded by this immutable string's length.
@PublishedApi
internal fun stringCharAt(value: String, index: Int): Char = value.codeUnit(index).toChar()
