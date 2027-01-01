/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.lua.test

import org.jetbrains.kotlin.lua.config.LuaTarget
import org.junit.jupiter.api.Assertions.assertEquals
import java.io.File

/** Leave discovery and entry point generation to the compiler, including when linking a test KLIB. */
fun compileLuaTestSuite(
    target: LuaTarget,
    output: File,
    sources: List<File> = emptyList(),
    include: File? = null,
    stdlibTest: Boolean = false,
    stdlibActuals: List<File> = emptyList(),
) {
    val libraries = target.testLibraries()
    val args = buildList {
        add("-lua-target")
        add(target.description)
        add("-libraries")
        add(libraries.joinToString(File.pathSeparator))
        if (stdlibTest) {
            // Like commonTest in :kotlin-stdlib, allow tests to inspect their own platform implementation.
            val stdlib = libraries.single { it.name.startsWith("kotlin-stdlib-lua") }
            add("-Xmulti-platform")
            add("-Xexpect-actual-classes")
            add("-Xcompanion-blocks")
            add("-Xcollection-literals")
            add("-opt-in=kotlin.uuid.ExperimentalUuidApi")
            add("-Xcommon-sources=" + sources.joinToString(",") { it.path })
            add("libraries/stdlib/lua/test/testUtils.kt")
            stdlibActuals.mapTo(this) { it.path }
            add("-Xfriend-modules=${stdlib.path}")
            add("-opt-in=kotlin.ExperimentalStdlibApi")
            add("-opt-in=kotlin.ExperimentalUnsignedTypes")
        }
        add("-Xverify-ir=error")
        add("-Xlua-enable-array-range-checks")
        add("-Xinteger-division-check")
        add("-output")
        add(output.path)
        if (include != null) add("-Xinclude=${include.path}")
        sources.mapTo(this) { it.path }
    }
    compileLuaTest(args, output)
}

fun runLuaStdlibTests(
    target: LuaTarget,
    directory: File,
    sources: List<File>,
    expectedCount: Int,
    stdlibActuals: List<File> = emptyList(),
    excludedTests: List<String> = emptyList(),
    timeoutMinutes: Long = 3,
) {
    val output = directory.resolve("tests.lua")
    val common = listOf(File("libraries/stdlib/common/test/testUtils.kt"), File("libraries/stdlib/test/testUtils.kt"))
    compileLuaTestSuite(target, output, common + sources, stdlibTest = true, stdlibActuals = stdlibActuals)
    val lines = runLuaTest(target, output, arguments = excludedTests.map { "--exclude=$it" }, timeoutMinutes = timeoutMinutes)
    assertEquals(expectedCount, lines.count { it.startsWith("##teamcity[testFinished ") }, lines.joinToString("\n"))
}
