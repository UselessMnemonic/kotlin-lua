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

// The shared array and collection tests use helpers defined alongside these other tests.
internal val arraySources = listOf(
    "collections/ArraysTest.kt",
    "collections/CollectionTest.kt",
    "collections/IterableTests.kt",
    "collections/SequenceTest.kt",
    "comparisons/OrderingTest.kt",
    "text/CharTest.kt",
    "text/StringTest.kt",
).map { File("libraries/stdlib/test", it) }

internal val mutableCollectionSources = listOf(
    "ArrayDequeTest.kt",
    "MutableCollectionsTest.kt",
    "MutableMapRemoveHashAtTest.kt",
).map { File("libraries/stdlib/test/collections", it) }

// Despite the directory name these are portable tests of the common collection factories.
internal val collectionFactorySources = File("libraries/stdlib/test/js").walkTopDown().filter { it.extension == "kt" }.sorted().toList()

class LuaStdlibCollectionsTest {
    @TempDir
    lateinit var directory: File

    private val helpers = listOf(
        "common/test/jsCollectionFactories.kt",
        "test/collections/CollectionBehaviors.kt",
        "test/collections/ComparisonDSL.kt",
    ).map { File("libraries/stdlib", it) }
    private val actuals = listOf(File("libraries/stdlib/lua/test/collectionStubs.kt"))

    @ParameterizedTest
    @EnumSource
    fun arrays(target: LuaTarget) {
        runLuaStdlibTests(target, directory, helpers + arraySources, expectedCount = 832, stdlibActuals = actuals)
    }

    @ParameterizedTest
    @EnumSource
    fun mutableCollections(target: LuaTarget) {
        // The map stress test runs 50,000 iterations against each of three implementations.
        runLuaStdlibTests(
            target, directory, helpers + mutableCollectionSources, expectedCount = 47,
            stdlibActuals = actuals, timeoutMinutes = 15,
        )
    }

    @ParameterizedTest
    @EnumSource
    fun collectionFactories(target: LuaTarget) {
        runLuaStdlibTests(target, directory, helpers + collectionFactorySources, expectedCount = 222, stdlibActuals = actuals)
    }
}
