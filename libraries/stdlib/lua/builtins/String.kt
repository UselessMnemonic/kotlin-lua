/*
 * Copyright 2010-2024 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin

import kotlin.lua.LuaString
import kotlin.lua.internal.*

/**
 * A sequence of UTF-16 code units backed by immutable canonical WTF-8 bytes.
 * Native byte strings must be validated before calling this constructor.
 */
public actual class String internal constructor(internal val bytes: LuaString) : Comparable<String>, CharSequence {
    public actual companion object {}

    private var nativeBytes: LuaString? = null

    internal fun utf8(): LuaString {
        val cached = nativeBytes
        if (cached != null) return cached
        val encoded = wtf8ToUtf8(bytes)
        nativeBytes = encoded
        return encoded
    }

    @kotlin.internal.IntrinsicConstEvaluation
    public actual operator fun plus(other: Any?): String {
        val right = other?.toString() ?: "null"
        return String(wtf8Concat(bytes, right.bytes))
    }

    @kotlin.internal.IntrinsicConstEvaluation
    public actual override val length: Int get() = wtf8Length(bytes)

    @kotlin.internal.IntrinsicConstEvaluation
    public actual override fun get(index: Int): Char = wtf8CodeUnitAt(bytes, index)

    public actual override fun subSequence(startIndex: Int, endIndex: Int): CharSequence =
        String(wtf8SubSequence(bytes, startIndex, endIndex))

    @kotlin.internal.IntrinsicConstEvaluation
    public actual override fun compareTo(other: String): Int {
        val leftSize = byteLength(bytes)
        val rightSize = byteLength(other.bytes)
        var left = 0
        var right = 0
        var leftUnit = 0
        var rightUnit = 0
        // A supplementary character and an isolated high surrogate can
        // have the same first code unit. Advance each byte cursor separately.
        while (left < leftSize && right < rightSize) {
            val order = wtf8CodeUnitAt(bytes, leftUnit, left).code - wtf8CodeUnitAt(other.bytes, rightUnit, right).code
            if (order != 0) return order
            val leftWidth = wtf8SequenceSize(bytes, left)
            val rightWidth = wtf8SequenceSize(other.bytes, right)
            leftUnit = if (leftWidth == 4 && leftUnit == 0) 1 else 0
            rightUnit = if (rightWidth == 4 && rightUnit == 0) 1 else 0
            if (leftUnit == 0) left += leftWidth
            if (rightUnit == 0) right += rightWidth
        }
        return when {
            left < leftSize -> 1
            right < rightSize -> -1
            else -> 0
        }
    }

    @kotlin.internal.IntrinsicConstEvaluation
    public actual override fun equals(other: Any?): Boolean = other is String && bytes === other.bytes

    public override fun hashCode(): Int {
        val size = byteLength(bytes)
        var result = 0
        var position = 0
        while (position < size) {
            val width = wtf8SequenceSize(bytes, position)
            result = result * 31 + wtf8CodeUnitAt(bytes, 0, position).code
            if (width == 4) result = result * 31 + wtf8CodeUnitAt(bytes, 1, position).code
            position += width
        }
        return result
    }

    @kotlin.internal.IntrinsicConstEvaluation
    public actual override fun toString(): String = this
}
