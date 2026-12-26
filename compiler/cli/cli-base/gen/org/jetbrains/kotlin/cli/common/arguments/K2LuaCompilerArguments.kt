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
        value = "-Xinteger-division-check",
        description = "Check for division by zero in integer arithmetic and throw ArithmeticException.",
    )
    var integerDivisionCheck: Boolean = false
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
        description = "Select the Lua language dialect (luau or 5.1). Required for compilation.",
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
