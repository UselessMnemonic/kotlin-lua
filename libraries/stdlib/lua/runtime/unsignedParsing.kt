/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.lua.internal

private fun invalidUnsigned(text: String, throwing: Boolean): KLong? {
    if (throwing) throw NumberFormatException("Invalid number format: '$text'")
    return null
}

@PublishedApi
internal fun parseUnsigned(text: String, radix: Int, width: Int, throwing: Boolean): KLong? {
    if (radix < 2 || radix > 36) throw IllegalArgumentException("radix $radix was not in valid range 2..36")
    if (text.wide) return invalidUnsigned(text, throwing)
    val bytes = text.bytes
    val size = byteLength(bytes)
    if (size == 0) return invalidUnsigned(text, throwing)
    var index = if (byte(bytes, 1) == '+'.code) 2 else 1
    if (index > size) return invalidUnsigned(text, throwing)

    val limit = when (width) {
        8 -> KLong(255, 0)
        16 -> KLong(65535, 0)
        32 -> KLong(-1, 0)
        else -> KLong(-1, -1)
    }
    val base = longFromInt(radix)
    val cutoff = ulongDivMod(limit, base, false)
    var result = KLong(0, 0)
    while (index <= size) {
        val code = byte(bytes, index)
        val digit = when {
            code >= 48 && code <= 57 -> code - 48
            code >= 65 && code <= 90 -> code - 55
            code >= 97 && code <= 122 -> code - 87
            else -> return invalidUnsigned(text, throwing)
        }
        if (digit >= radix || ulongCompare(result, cutoff) > 0) return invalidUnsigned(text, throwing)
        val product = longMultiply(result, base)
        val addend = longFromInt(digit)
        if (ulongCompare(product, longSubtract(limit, addend)) > 0) return invalidUnsigned(text, throwing)
        result = longAdd(product, addend)
        index++
    }
    return result
}

@PublishedApi
internal fun narrowUnsigned(value: KLong?, width: Int): Int? {
    if (value == null) return null
    val shift = 32 - width
    return (value.low shl shift) shr shift
}
