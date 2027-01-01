/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.lua.test

import org.jetbrains.kotlin.lua.config.LuaTarget
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import java.io.File

internal val languageAndConversionSources = listOf(
    "collections/CollectionBehaviors.kt",
    "collections/ComparisonDSL.kt",
    "concurrent/atomics/AtomicArrayCommonTest.kt",
    "concurrent/atomics/AtomicCommonTest.kt",
    "coroutines/debug/StackTraceRecoverableTest.kt",
    "enums/EnumEntriesFactoryTest.kt",
    "enums/EnumEntriesListTest.kt",
    "exceptions/ExceptionTest.kt",
    "properties/delegation/DelegationTest.kt",
    "properties/delegation/MapAccessorsTest.kt",
    "properties/delegation/PropertyReferenceTest.kt",
    "properties/delegation/lazy/LazyValuesTest.kt",
    "ranges/RangeIterationTest.kt",
    "reflection/KClassTest.kt",
    "reflection/KTypeProjectionTest.kt",
    "text/StringNumberConversionTest.kt",
    "utils/DeepRecursiveTest.kt",
).map { File("libraries/stdlib/test", it) }

internal val numbersAndTimeSources = listOf(
    "io.encoding/Base64Test.kt",
    "numbers/MathTest.kt",
    "numbers/NumbersTest.kt",
    "random/RandomTest.kt",
    "random/XorWowRandomImplTest.kt",
    "time/DurationParserTest.kt",
    "time/DurationTest.kt",
    "time/DurationTestUtils.kt",
    "time/DurationUnitTest.kt",
    "time/InstantIsoStringsTest.kt",
    "time/InstantTest.kt",
    "time/MeasureTimeTest.kt",
    "time/TestTimeSourceTest.kt",
    "time/TimeMarkTest.kt",
    "time/TimeSourceClockTest.kt",
    "uuid/UuidTest.kt",
).map { File("libraries/stdlib/test", it) }

class LuaStdlibCommonTest {
    @TempDir
    lateinit var directory: File

    @ParameterizedTest
    @EnumSource
    fun languageAndConversions(target: LuaTarget) {
        // The JS array test checks runtime type identity without using JS APIs.
        val arrayTest = File("libraries/stdlib/js/test/collections/ArraysJsTest.kt")
        // PlatformContractsTest checks binary64 scalar Float parsing and native tostring.
        val excluded = listOf(
            "StringNumberConversionTest.toFloat",
            "FpNumberToStringTest.doubleTest",
            "FpNumberToStringTest.floatTest",
        )
        runLuaStdlibTests(
            target, directory, languageAndConversionSources + arrayTest, expectedCount = 200 - excluded.size,
            stdlibActuals = listOf(File("libraries/stdlib/lua/test/PlatformContractsTest.kt")),
            excludedTests = excluded,
        )
    }

    @ParameterizedTest
    @EnumSource
    fun numbersAndTime(target: LuaTarget) {
        val excluded = buildList {
            // Stock Lua and Luau have no cryptographically secure random source.
            add("UuidTest.random")
            add("UuidTest.testV7UuidStructure")
            add("UuidTest.testConsequentV7Uuids")
            add("UuidTest.testV7UuidGenerationForNonMonotonicClock")
            add("UuidTest.testV7GenerateUnordered")
            // PUC-Lua's os.time can return the same second across a short calculation.
            if (target != LuaTarget.LUAU) {
                add("MeasureTimeTest.measureTimeOfCalc")
                add("MeasureTimeTest.measureTimeAndResult")
                add("TimeMarkTest.defaultTimeMarkAdjustment")
            }
        }
        runLuaStdlibTests(
            target, directory, numbersAndTimeSources, expectedCount = 216 - excluded.size,
            excludedTests = excluded, timeoutMinutes = 15,
        )
    }
}
