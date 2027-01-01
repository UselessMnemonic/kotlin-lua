/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package test.lua

import kotlin.lua.LuaString
import kotlin.lua.decodeUtf8
import kotlin.test.*
import kotlin.time.Duration.Companion.microseconds
import kotlin.time.Instant
import kotlin.time.TimeSource
import kotlin.time.measureTimedValue
import kotlin.uuid.Uuid

private external fun tostring(value: Double): LuaString

class PlatformContractsTest {
    @Test
    fun scalarFloatParsing() {
        for (text in listOf("0x.11ff33P2", "0x11.ff33P2", "0x11.ff33p-2", "-0x11.ff33p-2", "7.7e1")) {
            assertEquals(text.toDouble(), text.toFloat().toDouble())
            assertEquals(text.toDouble(), text.toFloatOrNull()?.toDouble())
        }
        assertEquals(0.2812011241912842, "0x.11ff33P2".toFloat().toDouble())
        assertNull("0x.11ff33P".toFloatOrNull())
        assertFailsWith<NumberFormatException> { "0x.11ff33P".toFloat() }
    }

    @Test
    fun nativeNumberFormatting() {
        fun render(value: Any?): String = value.toString()

        val values = listOf(
            0.5, -0.5, 0.0, -0.0, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY,
            1.234123412431233E107, 1.2341234124312331E107, 1.2341234124312332E107,
        )
        for (value in values) {
            val expected = tostring(value).decodeUtf8()
            assertEquals(expected, value.toString())
            assertEquals(expected, value.toFloat().toString())
            assertEquals(expected, "$value")
            assertEquals(expected, "${value.toFloat()}")
            assertEquals(expected, render(value))
            assertEquals(expected, render(value.toFloat()))
        }
        assertEquals("null", render(null))
    }

    @Test
    fun shortMeasurementsMayShareAClockTick() {
        val mark = TimeSource.Monotonic.markNow()
        val (result, elapsed) = measureTimedValue { "OK" }
        assertEquals("OK", result)
        assertFalse(elapsed.isNegative())
        assertTrue(mark.elapsedNow() >= elapsed)
        assertEquals(300.microseconds, (mark + 100.microseconds) - (mark - 200.microseconds))
    }

    @Test
    fun uuidGenerationRequiresSecureRandomness() {
        assertFailsWith<UnsupportedOperationException> { Uuid.random() }
        assertFailsWith<UnsupportedOperationException> { Uuid.generateV4() }
        assertFailsWith<UnsupportedOperationException> { Uuid.generateV7() }
        assertFailsWith<UnsupportedOperationException> { Uuid.generateV7NonMonotonicAt(Instant.fromEpochMilliseconds(0)) }
    }
}
