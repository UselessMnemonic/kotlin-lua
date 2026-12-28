/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.lua.internal

import kotlin.lua.LuaQualifier
import kotlin.lua.LuaString

/** Only erased Kotlin values need a distinct classifier. */
internal class KChar(val value: Char) {
    override fun equals(other: Any?): Boolean = other is KChar && value == other.value
    override fun hashCode(): Int = value.code
    override fun toString(): String = charToString(value)
}

@PublishedApi
internal fun boxChar(value: Char?): KChar? = if (value == null) null else KChar(value)

@PublishedApi
internal fun unboxChar(value: KChar?): Char? = value?.value

@LuaQualifier("string")
private external fun char(byte: Int): LuaString

@LuaQualifier("string")
private external fun char(first: Int, second: Int): LuaString

@LuaQualifier("string")
private external fun char(first: Int, second: Int, third: Int): LuaString

@PublishedApi
internal fun charToString(value: Char?): String = if (value == null) "null" else String(wtf8Char(value))

// One UTF-16 code unit is at most three WTF-8 bytes, even for an isolated surrogate.
internal fun wtf8Char(value: Char): LuaString {
    val code = value.code
    if (code < 0x80) return char(code)
    val last = 0x80 + code % 64
    if (code < 0x800) return char(0xC0 + (code ushr 6), last)
    return char(0xE0 + (code ushr 12), 0x80 + (code ushr 6) % 64, last)
}
