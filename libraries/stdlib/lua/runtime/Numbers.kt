/*
 * Copyright 2010-2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin

@SinceKotlin("1.4")
public actual fun Int.countOneBits(): Int {
    // Hacker's Delight 5-1 algorithm
    var v = this
    v = (v and 0x55555555) + (v.ushr(1) and 0x55555555)
    v = (v and 0x33333333) + (v.ushr(2) and 0x33333333)
    v = (v and 0x0F0F0F0F) + (v.ushr(4) and 0x0F0F0F0F)
    v = (v and 0x00FF00FF) + (v.ushr(8) and 0x00FF00FF)
    v = (v and 0x0000FFFF) + (v.ushr(16))
    return v
}

@SinceKotlin("1.4")
public actual fun Int.countLeadingZeroBits(): Int {
    var bits = this
    bits = bits or (bits ushr 1)
    bits = bits or (bits ushr 2)
    bits = bits or (bits ushr 4)
    bits = bits or (bits ushr 8)
    bits = bits or (bits ushr 16)
    return Int.SIZE_BITS - bits.countOneBits()
}

@SinceKotlin("1.4")
public actual fun Int.countTrailingZeroBits(): Int = (takeLowestOneBit() - 1).countOneBits()

@SinceKotlin("1.4")
public actual fun Int.takeHighestOneBit(): Int = if (this == 0) 0 else Int.MIN_VALUE ushr countLeadingZeroBits()

@SinceKotlin("1.4")
public actual fun Int.takeLowestOneBit(): Int = this and -this

@SinceKotlin("1.6")
public actual fun Int.rotateLeft(bitCount: Int): Int = shl(bitCount) or ushr(-bitCount)

@SinceKotlin("1.6")
public actual fun Int.rotateRight(bitCount: Int): Int = ushr(bitCount) or shl(-bitCount)

@SinceKotlin("1.4")
public actual fun Long.countOneBits(): Int = (this ushr 32).toInt().countOneBits() + toInt().countOneBits()

@SinceKotlin("1.4")
public actual fun Long.countLeadingZeroBits(): Int {
    val high = (this ushr 32).toInt()
    return if (high == 0) Int.SIZE_BITS + toInt().countLeadingZeroBits() else high.countLeadingZeroBits()
}

@SinceKotlin("1.4")
public actual fun Long.countTrailingZeroBits(): Int {
    val low = toInt()
    return if (low == 0) Int.SIZE_BITS + (this ushr 32).toInt().countTrailingZeroBits() else low.countTrailingZeroBits()
}

@SinceKotlin("1.4")
public actual fun Long.takeHighestOneBit(): Long = if (this == 0L) 0L else Long.MIN_VALUE ushr countLeadingZeroBits()

@SinceKotlin("1.4")
public actual fun Long.takeLowestOneBit(): Long = this and -this

@SinceKotlin("1.6")
public actual fun Long.rotateLeft(bitCount: Int): Long = shl(bitCount) or ushr(-bitCount)

@SinceKotlin("1.6")
public actual fun Long.rotateRight(bitCount: Int): Long = ushr(bitCount) or shl(-bitCount)
