/*
 * Copyright 2010-2022 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.time

import kotlin.lua.LuaQualifier
import kotlin.math.roundToLong
import kotlin.time.TimeSource.Monotonic.ValueTimeMark

@LuaQualifier("os")
private external fun time(): Double

@LuaQualifier("os")
private external fun difftime(t2: Double, t1: Double): Double

// PUC-Lua has no standard monotonic clock. os.clock reports process CPU time.
// Use the calendar-time fallback permitted by TimeSource.Monotonic, with
// second resolution on typical systems and subject to system clock changes.
@SinceKotlin("1.3")
internal actual object MonotonicTimeSource : TimeSource.WithComparableMarks {
    private val zero = time()
    private fun read(): Long = (difftime(time(), zero) * 1_000_000_000).roundToLong()
    override fun toString(): String = "TimeSource(os.time())"
    actual override fun markNow(): ValueTimeMark = ValueTimeMark(read())
    actual fun elapsedFrom(timeMark: ValueTimeMark): Duration =
        saturatingDiff(read(), timeMark.reading, DurationUnit.NANOSECONDS)

    actual fun differenceBetween(one: ValueTimeMark, another: ValueTimeMark): Duration =
        saturatingOriginsDiff(one.reading, another.reading, DurationUnit.NANOSECONDS)

    actual fun adjustReading(timeMark: ValueTimeMark, duration: Duration): ValueTimeMark =
        ValueTimeMark(saturatingAdd(timeMark.reading, DurationUnit.NANOSECONDS, duration))
}

@Suppress("ACTUAL_WITHOUT_EXPECT") // visibility
internal actual typealias ValueTimeMarkReading = Long
