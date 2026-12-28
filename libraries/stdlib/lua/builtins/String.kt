/*
 * Copyright 2010-2024 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin

import kotlin.lua.LuaString
import kotlin.lua.internal.*

/** Immutable ASCII bytes or little-endian UTF-16 code units without a BOM. */
public actual class String internal constructor(
    internal val bytes: LuaString,
    internal val wide: Boolean,
) : Comparable<String>, CharSequence {
    public actual companion object {}

    private var nativeBytes: LuaString? = null

    internal fun utf8(): LuaString {
        if (!wide) return bytes
        val cached = nativeBytes
        if (cached != null) return cached
        val encoded = encodeUtf8(this)
        nativeBytes = encoded
        return encoded
    }

    @kotlin.internal.IntrinsicConstEvaluation
    public actual operator fun plus(other: Any?): String = stringConcat(this, other?.toString() ?: "null")

    @kotlin.internal.IntrinsicConstEvaluation
    public actual override val length: Int get() = if (wide) byteLength(bytes) ushr 1 else byteLength(bytes)

    @kotlin.internal.IntrinsicConstEvaluation
    public actual override fun get(index: Int): Char {
        if (index < 0 || index >= length) throw IndexOutOfBoundsException()
        return codeUnit(index).toChar()
    }

    internal fun codeUnit(index: Int): Int {
        if (!wide) return byte(bytes, index + 1)
        val offset = index * 2
        return byte(bytes, offset + 1) + byte(bytes, offset + 2) * 256
    }

    public actual override fun subSequence(startIndex: Int, endIndex: Int): CharSequence {
        if (startIndex < 0 || endIndex < startIndex || endIndex > length) throw IndexOutOfBoundsException()
        if (!wide) return String(sub(bytes, startIndex + 1, endIndex), false)
        return compactString(sub(bytes, startIndex * 2 + 1, endIndex * 2))
    }

    @kotlin.internal.IntrinsicConstEvaluation
    public actual override fun compareTo(other: String): Int {
        val size = length
        val otherSize = other.length
        var index = 0
        while (index < size && index < otherSize) {
            val order = codeUnit(index) - other.codeUnit(index)
            if (order != 0) return order
            index++
        }
        return size - otherSize
    }

    @kotlin.internal.IntrinsicConstEvaluation
    public actual override fun equals(other: Any?): Boolean =
        other is String && wide == other.wide && bytes === other.bytes

    public override fun hashCode(): Int {
        val size = length
        var result = 0
        var index = 0
        while (index < size) {
            result = result * 31 + codeUnit(index)
            index++
        }
        return result
    }

    @kotlin.internal.IntrinsicConstEvaluation
    public actual override fun toString(): String = this
}
