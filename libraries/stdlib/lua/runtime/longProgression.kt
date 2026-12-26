/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.lua.internal

// The step is signed and last is reachable. Empty open ranges keep an
// explicit flag because the predecessor of Long.MIN_VALUE wraps.
internal class KLongProgression(val first: Long, val last: Long, val step: Long, val empty: Boolean)

@PublishedApi
internal fun longRange(first: Long, bound: Long, descending: Boolean, exclusive: Boolean): KLongProgression {
    val empty = if (descending) first < bound else if (exclusive) first >= bound else first > bound
    val last = if (exclusive && !empty) bound - 1 else bound
    return KLongProgression(first, last, if (descending) -1L else 1L, empty)
}

@PublishedApi
internal fun longReversed(range: KLongProgression): KLongProgression =
    KLongProgression(range.last, range.first, -range.step, range.empty)

// As in kotlin.internal.getProgressionLastElement, subtract residues
// instead of endpoints: the full signed span exceeds Long.MAX_VALUE.
private fun positiveMod(value: Long, modulus: Long): Long {
    val remainder = value % modulus
    return if (remainder < 0L) remainder + modulus else remainder
}

@PublishedApi
internal fun longStep(range: KLongProgression, magnitude: Long): KLongProgression {
    if (magnitude <= 0L) throw IllegalArgumentException("Step must be positive, was: $magnitude.")
    val descending = range.step < 0L
    val step = if (descending) -magnitude else magnitude
    if (range.empty) return KLongProgression(range.first, range.last, step, true)
    val distance = positiveMod(range.last, magnitude) - positiveMod(range.first, magnitude)
    val offset = positiveMod(if (descending) -distance else distance, magnitude)
    val last = if (descending) range.last + offset else range.last - offset
    return KLongProgression(range.first, last, step, false)
}

@PublishedApi
internal fun longStart(range: KLongProgression): Long? = if (range.empty) null else range.first

@PublishedApi
internal fun longNext(range: KLongProgression, current: Long): Long? =
    if (current == range.last) null else current + range.step

// Flipping the sign bit maps unsigned order to signed order without changing
// distances. Apply the same operation to recover the loop variable.
@PublishedApi
internal fun flipLongSign(value: KLong): KLong = KLong(value.low, value.high xor -2147483648)
