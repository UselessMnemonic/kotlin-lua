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
import test.text.compareConversion
import test.text.floatTotalOrderEquals

private external fun tostring(value: Double): LuaString

class PlatformContractsTest {
    @Test
    fun scalarFloatParsing() {
        // StringNumberConversionTest.toFloat assumes binary32 rounding of hexadecimal values.
        // Use the same assertion helpers, with the expected binary64 value for Lua scalars.
        compareConversion(String::toFloat, String::toFloatOrNull, ::floatTotalOrderEquals) {
            assertProduces("0", 0f)
            assertProduces("-0", -0f)
            assertProduces("+0", 0f)
            assertProduces("-77", -77f)
            assertProduces("\t-77 \n", -77f)
            assertProduces("-1.77", -1.77f)
            assertProduces("+.77", 0.77f)
            for (input in listOf("77.", "77.0", "7.7e1", "+770e-1")) assertProduces(input, 77f)
            for (i in 0..0x20) {
                assertProduces("${i.toChar()}77", 77f)
                assertProduces("77${i.toChar()}", 77f)
            }
            assertProduces("NaN", Float.NaN)
            assertProduces("-NaN", Float.NaN)
            assertProduces("Infinity", Float.POSITIVE_INFINITY)
            assertProduces("+Infinity", Float.POSITIVE_INFINITY)
            assertProduces("-Infinity", Float.NEGATIVE_INFINITY)
            for (power in listOf("2147483647", "20000000000", "30000000000")) {
                assertProduces("123e$power", Float.POSITIVE_INFINITY)
                assertProduces("-123e$power", Float.NEGATIVE_INFINITY)
                assertProduces("123e-$power", 0f)
                assertProduces("-123e-$power", -0f)
            }
            assertProduces("0e9999999999999", 0f)
            assertProduces("-0e9999999999999", -0f)
            for (suffix in listOf("", "f", "F", "d", "D")) {
                assertProduces("1$suffix", 1f)
                assertProduces("1.5$suffix", 1.5f)
                assertProduces("1234$suffix", 1234f)
                assertProduces("123e4$suffix", 1230000f)
                assertProduces("0x34.0P0$suffix", 52f)
                assertProduces("0x34.P0$suffix", 52f)
                assertProduces("0x.340P6$suffix", 13f)
            }
            assertProduces("1e+1", 10f)
            assertProduces("1e-1", 0.1f)
            assertProduces("0x.11ff33P2", 0.2812011241912842.toFloat())
            assertProduces("0x11ff33p2", 4717772.0.toFloat())
            assertProduces("0x11ff33P2", 4717772.0.toFloat())
            assertProduces("0x11ff33.P2", 4717772.0.toFloat())
            assertProduces("0x11.ff33P2", 71.98748779296875.toFloat())
            assertProduces("0x11.ff33p-2", 4.499217987060547.toFloat())
            assertProduces("-0x11.ff33p-2", -4.499217987060547.toFloat())
            assertProduces("-0x23c52a19.a4b105bp5F", -19203965748.586437.toFloat())
            assertProduces("0xe0934860.a0b6336dp5F", 120567958548.08896.toFloat())
            assertProduces("0xdfba4a5a.442c247fp2F", 15014111593.065195.toFloat())
            assertProduces("0xf60eb772.876d3d22p4F", 66050553640.46417.toFloat())
            assertProduces("0x12d0f6a8.39d345aap1F", 631369040.45176.toFloat())
            assertProduces("-0x4f3eb359.d02e4c7bp6F", -85088589428.04521.toFloat())
            assertProduces("0xcd9914b4.4c3965b2p2F", 13797446353.191004.toFloat())
            assertProduces("0xba2ca920.ddbeef3bp6F", 199903299639.43646.toFloat())
            assertProduces("-0x1cff28ef.a5b64c34p5F", -15567494644.714012.toFloat())
            assertProduces("-0x76510851.88358a6ap4F", -31760352536.513073.toFloat())
            assertProduces("0xdefadb4e.2b55606p1F", 7481964188.338543.toFloat())

            val invalid = listOf(
                "7..7", "007 not a number", "", "   ", "2.-", "0e12notvalid3", "Inf1N1tY", "0xNaN", "-", "+",
                "naN", "-nAn", "-infinity", ".", "0x.", "0x.p", "0x.p1", "0x11ff33", "0x1f", "0x2D", "0x.11ff33",
                "0x11ff33.22ee44", "0x11ff33P", "0x.11ff33p", "0x11ff33.22ee44P", "0x23P+", "0x23p-",
                "123z4", "123e4t", ".123z4", ".123e4t", "2.123z4", "2.123e4t", "1g", "1.5g", "1234g", "123e4g",
                "1ez1", "1e+z1", "1e-z1",
            )
            for (input in invalid) assertFailsOrNull(input)
        }
    }

    @Test
    fun qualifiedNameFallback() {
        @Suppress("UNSUPPORTED", "UNSUPPORTED_REFLECTION_API")
        assertNull(PlatformContractsTest::class.qualifiedName)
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
