/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.lua.test

import org.jetbrains.kotlin.lua.config.LuaTarget
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class LuaStdlibTest {
    private val sources = listOf(
        "autoCloseable/AutoCloseableConstructorFunctionTest.kt",
        "autoCloseable/UseAutoCloseableResourceTest.kt",
        "collections/AbstractListTest.kt",
        "collections/GroupingTest.kt",
        "collections/HashMapCompactTest.kt",
        "collections/IteratorsTest.kt",
        "collections/ListBinarySearchTest.kt",
        "collections/ListSpecificTest.kt",
        "collections/SetOperationsTest.kt",
        "collections/StoredKeyIdentityTest.kt",
        "collections/UByteValueSetTest.kt",
        "comparisons/BooleanOrderingTest.kt",
        "coroutines/AbstractCoroutineContextElementTest.kt",
        "coroutines/ContinuationInterceptorKeyTest.kt",
        "coroutines/CoroutineContextTest.kt",
        "coroutines/CoroutinesReferenceValuesTest.kt",
        "coroutines/ResultTest.kt",
        "coroutines/SequenceBuilderTest.kt",
        "coroutines/cancellation/CancellationExceptionTest.kt",
        "generated/minmax/MinMaxArrayTest.kt",
        "generated/minmax/MinMaxByteArrayTest.kt",
        "generated/minmax/MinMaxCharArrayTest.kt",
        "generated/minmax/MinMaxCharSequenceTest.kt",
        "generated/minmax/MinMaxDoubleArrayTest.kt",
        "generated/minmax/MinMaxFloatArrayTest.kt",
        "generated/minmax/MinMaxIntArrayTest.kt",
        "generated/minmax/MinMaxIterableTest.kt",
        "generated/minmax/MinMaxLongArrayTest.kt",
        "generated/minmax/MinMaxSequenceTest.kt",
        "generated/minmax/MinMaxShortArrayTest.kt",
        "generated/minmax/MinMaxUByteArrayTest.kt",
        "generated/minmax/MinMaxUIntArrayTest.kt",
        "generated/minmax/MinMaxULongArrayTest.kt",
        "generated/minmax/MinMaxUShortArrayTest.kt",
        "numbers/BitwiseOperationsTest.kt",
        "numbers/BuiltinCompanionTest.kt",
        "numbers/ConversionTest.kt",
        "numbers/FloorDivModTest.kt",
        "numbers/NaNPropagationTest.kt",
        "numbers/PrimitiveLongTest.kt",
        "ranges/CoercionTest.kt",
        "ranges/ProgressionLastElementTest.kt",
        "ranges/RangeTest.kt",
        "ranges/URangeTest.kt",
        "unsigned/UComparisonsTest.kt",
        "unsigned/UIntTest.kt",
        "unsigned/ULongTest.kt",
        "unsigned/UMathTest.kt",
        "unsigned/UNumbersTest.kt",
        "utils/BooleanTest.kt",
        "utils/HashCodeTest.kt",
        "utils/KotlinVersionTest.kt",
        "utils/LazyTest.kt",
        "utils/PreconditionsTest.kt",
        "utils/TODOTest.kt",
        "utils/TuplesTest.kt",
    ).map { File("libraries/stdlib/test", it) }

    private val generated = listOf("alldistinct", "allequal", "issorted").flatMap { group ->
        val directory = File("libraries/stdlib/test/generated", group)
        requireNotNull(directory.listFiles()).filter { it.extension == "kt" }.sortedBy { it.name }
    }

    private val collections = listOf(
        "common/test/jsCollectionFactories.kt",
        "test/collections/AbstractCollectionsTest.kt",
        "test/collections/CollectionBehaviors.kt",
        "test/collections/ComparisonDSL.kt",
        "test/collections/ConcurrentModificationTest.kt",
        "test/collections/ContainerBuilderTest.kt",
        "test/collections/MapTest.kt",
        "test/collections/ReversedViewsTest.kt",
        "test/collections/SequenceTest.kt",
        "test/collections/UnsignedArraysTest.kt",
    ).map { File("libraries/stdlib", it) }
    private val collectionActuals = listOf(File("libraries/stdlib/lua/test/collectionStubs.kt"))

    @Test
    fun allSharedSourcesPresent() {
        val root = File("libraries/stdlib/test")
        val shared = root.walkTopDown().filter { it.extension == "kt" }.toSet()
        val registered = sources + generated + collections + textSources + arraySources +
                mutableCollectionSources + collectionFactorySources + languageAndConversionSources + numbersAndTimeSources
        val covered = registered.toSet() + root.resolve("testUtils.kt")
        assertEquals(emptySet<File>(), shared - covered, "Assign new shared stdlib sources to a Lua test group")
    }

    @Test
    fun lua51(@TempDir directory: File) =
        runLuaStdlibTests(LuaTarget.LUA_5_1, directory, sources, expectedCount = 558)

    @Test
    fun lua53(@TempDir directory: File) =
        runLuaStdlibTests(LuaTarget.LUA_5_3, directory, sources, expectedCount = 558)

    @Test
    fun luau(@TempDir directory: File) =
        runLuaStdlibTests(LuaTarget.LUAU, directory, sources, expectedCount = 558)

    @Test
    fun lua51Generated(@TempDir directory: File) =
        runLuaStdlibTests(LuaTarget.LUA_5_1, directory, generated, expectedCount = 300)

    @Test
    fun lua53Generated(@TempDir directory: File) =
        runLuaStdlibTests(LuaTarget.LUA_5_3, directory, generated, expectedCount = 300)

    @Test
    fun luauGenerated(@TempDir directory: File) =
        runLuaStdlibTests(LuaTarget.LUAU, directory, generated, expectedCount = 300)

    @Test
    fun lua51Collections(@TempDir directory: File) =
        runLuaStdlibTests(LuaTarget.LUA_5_1, directory, collections, expectedCount = 322, stdlibActuals = collectionActuals)

    @Test
    fun lua53Collections(@TempDir directory: File) =
        runLuaStdlibTests(LuaTarget.LUA_5_3, directory, collections, expectedCount = 322, stdlibActuals = collectionActuals)

    @Test
    fun luauCollections(@TempDir directory: File) =
        runLuaStdlibTests(LuaTarget.LUAU, directory, collections, expectedCount = 322, stdlibActuals = collectionActuals)
}
