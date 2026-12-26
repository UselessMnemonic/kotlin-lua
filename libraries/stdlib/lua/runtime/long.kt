/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.lua.internal

// As in Kotlin/JS boxedLong.kt, both words are signed Ints. Only the high
// word carries the sign of the complete value.
@PublishedApi
internal class KLong(val low: Int, val high: Int)

@PublishedApi
internal fun longFromBits(low: Int, high: Int): KLong = KLong(low, high)

@PublishedApi
internal fun longEquals(a: KLong?, b: KLong?): Boolean {
    if (a == null) return b == null
    if (b == null) return false
    return a.low == b.low && a.high == b.high
}

@PublishedApi
internal fun longCompare(a: KLong, b: KLong): Int {
    if (a.high != b.high) return a.high.compareTo(b.high)
    // Flip the sign bit to compare the low halves as unsigned integers.
    return (a.low + -2147483648).compareTo(b.low + -2147483648)
}

@PublishedApi
internal fun longFromInt(value: Int): KLong = KLong(value, value shr 31)

@PublishedApi
internal fun longToInt(value: KLong): Int = value.low

// Kotlin/JS boxedLong.kt, algorithms 1 and 2. Compare the low words
// modulo 2^32, then propagate exactly one carry or borrow.
@PublishedApi
internal fun longAdd(a: KLong, b: KLong): KLong {
    val low = a.low + b.low
    val carry = if (low + -2147483648 < a.low + -2147483648) 1 else 0
    return KLong(low, a.high + b.high + carry)
}

@PublishedApi
internal fun longSubtract(a: KLong, b: KLong): KLong {
    val low = a.low - b.low
    val borrow = if (low + -2147483648 > a.low + -2147483648) 1 else 0
    return KLong(low, a.high - b.high - borrow)
}

@PublishedApi
internal fun longNegate(value: KLong): KLong =
    KLong(-value.low, -value.high - if (value.low == 0) 0 else 1)

@PublishedApi
internal fun longAnd(a: KLong, b: KLong): KLong = KLong(a.low and b.low, a.high and b.high)

@PublishedApi
internal fun longOr(a: KLong, b: KLong): KLong = KLong(a.low or b.low, a.high or b.high)

@PublishedApi
internal fun longXor(a: KLong, b: KLong): KLong = KLong(a.low xor b.low, a.high xor b.high)

@PublishedApi
internal fun longInv(value: KLong): KLong = KLong(value.low.inv(), value.high.inv())

// Like Kotlin/JS, bit 5 selects the word and Int shifts mask the remaining
// distance. Split the cross-word shift so a distance of zero transfers no bits.
// The shifted fields are disjoint, so addition implements OR without a bit loop.
@PublishedApi
internal fun longShl(value: KLong, distance: Int): KLong {
    if (distance and 32 != 0) return KLong(0, value.low shl distance)
    val carry = (value.low ushr 1) ushr (31 - distance)
    return KLong(value.low shl distance, (value.high shl distance) + carry)
}

@PublishedApi
internal fun longShr(value: KLong, distance: Int): KLong {
    if (distance and 32 != 0) return KLong(value.high shr distance, value.high shr 31)
    val carry = (value.high shl 1) shl (31 - distance)
    return KLong((value.low ushr distance) + carry, value.high shr distance)
}

@PublishedApi
internal fun longUshr(value: KLong, distance: Int): KLong {
    if (distance and 32 != 0) return KLong(value.high ushr distance, 0)
    val carry = (value.high shl 1) shl (31 - distance)
    return KLong((value.low ushr distance) + carry, value.high ushr distance)
}
