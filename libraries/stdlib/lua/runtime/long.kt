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
