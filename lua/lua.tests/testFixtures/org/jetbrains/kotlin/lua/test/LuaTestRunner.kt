/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.lua.test

import org.jetbrains.kotlin.lua.config.LuaTarget
import java.io.File

/** Leave discovery and entry point generation to the compiler, including when linking a test KLIB. */
fun compileLuaTestSuite(
    target: LuaTarget,
    output: File,
    sources: List<File> = emptyList(),
    include: File? = null,
    stdlibTest: Boolean = false,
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
            add("-Xcommon-sources=" + sources.joinToString(",") { it.path })
            add("libraries/stdlib/lua/test/testUtils.kt")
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
