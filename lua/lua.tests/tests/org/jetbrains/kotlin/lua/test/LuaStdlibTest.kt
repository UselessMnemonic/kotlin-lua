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
        "comparisons/OrderingTest.kt",
        "coroutines/AbstractCoroutineContextElementTest.kt",
        "coroutines/ContinuationInterceptorKeyTest.kt",
        "coroutines/CoroutineContextTest.kt",
        "coroutines/ResultTest.kt",
        "coroutines/SequenceBuilderTest.kt",
        "coroutines/cancellation/CancellationExceptionTest.kt",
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

    @Test
    fun lua51(@TempDir directory: File) = runLuaStdlibTests(LuaTarget.LUA_5_1, directory)

    @Test
    fun lua53(@TempDir directory: File) = runLuaStdlibTests(LuaTarget.LUA_5_3, directory)

    @Test
    fun luau(@TempDir directory: File) = runLuaStdlibTests(LuaTarget.LUAU, directory)

    private fun runLuaStdlibTests(target: LuaTarget, directory: File) {
        val output = directory.resolve("tests.lua")
        compileLuaTestSuite(target, output, sources, stdlibTest = true)
        val lines = runLuaTest(target, output)
        assertEquals(359, lines.count { it.startsWith("##teamcity[testFinished ") }, lines.joinToString("\n"))
    }
}
