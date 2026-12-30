/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.lua.internal

@PublishedApi
internal fun longRange(first: Long, bound: Long, descending: Boolean, exclusive: Boolean): LongProgression {
    if (descending) return LongProgression.fromClosedRange(first, bound, -1L)
    if (exclusive && bound == Long.MIN_VALUE) return LongRange.EMPTY
    return LongRange(first, if (exclusive) bound - 1 else bound)
}

@PublishedApi
internal fun longReversed(range: LongProgression): LongProgression =
    LongProgression.fromClosedRange(range.last, range.first, -range.step)

@PublishedApi
internal fun longStep(range: LongProgression, magnitude: Long): LongProgression {
    if (magnitude <= 0L) throw IllegalArgumentException("Step must be positive, was: $magnitude.")
    return LongProgression.fromClosedRange(range.first, range.last, if (range.step < 0L) -magnitude else magnitude)
}

@PublishedApi
internal fun longStart(range: LongProgression): Long? = if (range.isEmpty()) null else range.first

@PublishedApi
internal fun longNext(range: LongProgression, current: Long): Long? =
    if (current == range.last) null else current + range.step

@PublishedApi
internal fun uintRange(first: UInt, bound: UInt, exclusive: Boolean): UIntRange =
    if (exclusive) first until bound else UIntRange(first, bound)

@PublishedApi
internal fun ulongRange(first: ULong, bound: ULong, exclusive: Boolean): ULongRange =
    if (exclusive) first until bound else ULongRange(first, bound)
