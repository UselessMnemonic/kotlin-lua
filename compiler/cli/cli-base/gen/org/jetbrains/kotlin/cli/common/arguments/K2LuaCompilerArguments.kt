/*
 * Copyright 2010-2024 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */
package org.jetbrains.kotlin.cli.common.arguments

import com.intellij.util.xmlb.annotations.Transient

// This file was generated automatically. See generator in :compiler:cli:cli-arguments-generator
// Please declare arguments in compiler/arguments/src/org/jetbrains/kotlin/arguments/description/LuaCompilerArguments.kt
// DO NOT MODIFY IT MANUALLY.

class K2LuaCompilerArguments : CommonCompilerArguments() {
    @Argument(
        value = "-Xfriend-modules",
        valueDescription = "<path>",
        description = "Paths to friend modules.",
    )
    var friendModules: String? = null
        set(value) {
            checkFrozen()
            field = if (value.isNullOrEmpty()) null else value
        }

    @Argument(
        value = "-Xinclude",
        valueDescription = "<path>",
        description = "Link the specified Kotlin/Lua KLIB as the main module without source files.",
    )
    var includes: String? = null
        set(value) {
            checkFrozen()
            field = if (value.isNullOrEmpty()) null else value
        }

    @Argument(
        value = "-Xinteger-division-check",
        description = "Check for division by zero in integer arithmetic and throw ArithmeticException.",
    )
    var integerDivisionCheck: Boolean = false
        set(value) {
            checkFrozen()
            field = value
        }

    @Argument(
        value = "-Xir-dce",
        description = "Perform experimental dead code elimination.",
    )
    var irDce: Boolean = false
        set(value) {
            checkFrozen()
            field = value
        }

    @Argument(
        value = "-Xklib-relative-path-base",
        description = """Relativize all the paths stored in a klib using the given path prefixes.
The supplied prefixes should be absolute paths to the directories containing the source code files.
Note: The prefixes are applied in the same order as they are passed in this CLI argument.""",
    )
    var relativePathBases: Array<String> = emptyArray()
        set(value) {
            checkFrozen()
            field = value
        }

    @Argument(
        value = "-Xlua-enable-array-range-checks",
        description = "Check Kotlin array indices and throw IndexOutOfBoundsException on out-of-range access.",
    )
    var luaEnableArrayRangeChecks: Boolean = false
        set(value) {
            checkFrozen()
            field = value
        }

    @Argument(
        value = "-Xlua-integer-width",
        valueDescription = "<32|64>",
        description = "Set the minimum Lua 5.3 integer width in bits (default: 32).",
    )
    var luaIntegerWidth: String? = null
        set(value) {
            checkFrozen()
            field = if (value.isNullOrEmpty()) null else value
        }

    @Argument(
        value = "-Xlua-long-as-number",
        description = "Erase Long to a native Lua number. Requires Lua 5.3 with -Xlua-integer-width=64.",
    )
    var luaLongAsNumber: Boolean = false
        set(value) {
            checkFrozen()
            field = value
        }

    @Argument(
        value = "-Xlua-strong-number-check",
        description = "Distinguish integer and floating-point values in Lua 5.3 type checks and casts.",
    )
    var luaStrongNumberCheck: Boolean = false
        set(value) {
            checkFrozen()
            field = value
        }

    @Argument(
        value = "-libraries",
        valueDescription = "<path>",
        description = "Paths to common metadata and Kotlin/Lua libraries, separated by the system path separator.",
    )
    var libraries: String? = null
        set(value) {
            checkFrozen()
            field = if (value.isNullOrEmpty()) null else value
        }

    @Argument(
        value = "-lua-target",
        valueDescription = "<dialect>",
        description = "Select the Lua language dialect (luau, 5.1, or 5.3). Required for compilation.",
    )
    var luaTarget: String? = null
        set(value) {
            checkFrozen()
            field = if (value.isNullOrEmpty()) null else value
        }

    @Argument(
        value = "-output",
        valueDescription = "<file>",
        description = "Write a Kotlin/Lua library (.klib) or an executable script (.lua or .luau).",
    )
    var outputFile: String? = null
        set(value) {
            checkFrozen()
            field = if (value.isNullOrEmpty()) null else value
        }

    @get:Transient
    @field:kotlin.jvm.Transient
    override val configurator: CommonCompilerArgumentsConfigurator = CommonCompilerArgumentsConfigurator()

    override fun copyOf(): Freezable = copyK2LuaCompilerArguments(this, K2LuaCompilerArguments())
}
