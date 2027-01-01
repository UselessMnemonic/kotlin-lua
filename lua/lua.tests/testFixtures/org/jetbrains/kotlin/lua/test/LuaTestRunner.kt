/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.lua.test

import org.jetbrains.kotlin.lua.config.LuaTarget
import java.io.File

/** Leave discovery and entry point generation to the compiler, including when linking a test KLIB. */
fun compileLuaTestSuite(target: LuaTarget, output: File, sources: List<File> = emptyList(), include: File? = null) {
    val args = buildList {
        add("-lua-target")
        add(target.description)
        add("-libraries")
        add(target.testLibraries().joinToString(File.pathSeparator))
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
