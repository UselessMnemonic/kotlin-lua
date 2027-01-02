/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.arguments.description

import org.jetbrains.kotlin.arguments.dsl.base.ExperimentalArgumentApi
import org.jetbrains.kotlin.arguments.dsl.base.KotlinCompilerPhase
import org.jetbrains.kotlin.arguments.dsl.base.KotlinReleaseVersion
import org.jetbrains.kotlin.arguments.dsl.base.asReleaseDependent
import org.jetbrains.kotlin.arguments.dsl.base.compilerArgumentsLevel
import org.jetbrains.kotlin.arguments.dsl.defaultFalse
import org.jetbrains.kotlin.arguments.dsl.defaultNull
import org.jetbrains.kotlin.arguments.dsl.types.BooleanType
import org.jetbrains.kotlin.arguments.dsl.types.PathType
import org.jetbrains.kotlin.arguments.dsl.types.SearchPathType
import org.jetbrains.kotlin.arguments.dsl.types.StringType

val actualLuaArguments by compilerArgumentsLevel(CompilerArgumentsLevelNames.luaArguments) {
    klibRelativePathBase(KotlinReleaseVersion.v2_5_0)

    compilerArgument {
        name = "output"
        compilerName = "outputFile"
        description = "Write a Kotlin/Lua library (.klib) or an executable script (.lua or .luau).".asReleaseDependent()
        valueType = StringType.defaultNull
        valueDescription = "<file>".asReleaseDependent()

        lifecycle(
            introducedVersion = KotlinReleaseVersion.v2_5_0,
        )
    }

    compilerArgument {
        name = "lua-target"
        description = "Select the Lua language dialect (luau, 5.1, or 5.3). Required for compilation.".asReleaseDependent()
        valueType = StringType.defaultNull
        valueDescription = "<dialect>".asReleaseDependent()

        lifecycle(
            introducedVersion = KotlinReleaseVersion.v2_5_0,
        )
    }

    @OptIn(ExperimentalArgumentApi::class)
    compilerArgument {
        name = "Xfriend-modules"
        description = "Paths to friend modules.".asReleaseDependent()
        valueType = StringType.defaultNull
        valueDescription = "<path>".asReleaseDependent()
        argumentType = SearchPathType.defaultNull

        lifecycle(
            introducedVersion = KotlinReleaseVersion.v2_5_0,
        )
    }

    @OptIn(ExperimentalArgumentApi::class)
    compilerArgument {
        name = "Xinclude"
        compilerName = "includes"
        description = "Link the specified Kotlin/Lua KLIB as the main module without source files.".asReleaseDependent()
        valueType = StringType.defaultNull
        valueDescription = "<path>".asReleaseDependent()
        argumentType = PathType.defaultNull

        lifecycle(
            introducedVersion = KotlinReleaseVersion.v2_5_0,
        )
        restrictedToCompilerPhase = KotlinCompilerPhase.BACKEND_COMPILATION
    }

    compilerArgument {
        name = "Xir-dce"
        description = "Perform experimental dead code elimination.".asReleaseDependent()
        valueType = BooleanType.defaultFalse

        lifecycle(
            introducedVersion = KotlinReleaseVersion.v2_5_0,
        )
        restrictedToCompilerPhase = KotlinCompilerPhase.BACKEND_COMPILATION
    }

    compilerArgument {
        name = "Xlua-integer-width"
        description = "Set the minimum Lua 5.3 integer width in bits (default: 32).".asReleaseDependent()
        valueType = StringType.defaultNull
        valueDescription = "<32|64>".asReleaseDependent()

        lifecycle(
            introducedVersion = KotlinReleaseVersion.v2_5_0,
        )
        restrictedToCompilerPhase = KotlinCompilerPhase.BACKEND_COMPILATION
    }

    compilerArgument {
        name = "Xlua-long-as-number"
        description = "Erase Long to a native Lua number. Requires Lua 5.3 with -Xlua-integer-width=64.".asReleaseDependent()
        valueType = BooleanType.defaultFalse

        lifecycle(
            introducedVersion = KotlinReleaseVersion.v2_5_0,
        )
        restrictedToCompilerPhase = KotlinCompilerPhase.BACKEND_COMPILATION
    }

    compilerArgument {
        name = "Xlua-strong-number-check"
        description = "Distinguish integer and floating-point values in Lua 5.3 type checks and casts.".asReleaseDependent()
        valueType = BooleanType.defaultFalse

        lifecycle(
            introducedVersion = KotlinReleaseVersion.v2_5_0,
        )
        restrictedToCompilerPhase = KotlinCompilerPhase.BACKEND_COMPILATION
    }

    compilerArgument {
        name = "Xinteger-division-check"
        description =
            "Check for division by zero in integer arithmetic and throw ArithmeticException.".asReleaseDependent()
        valueType = BooleanType.defaultFalse

        lifecycle(
            introducedVersion = KotlinReleaseVersion.v2_5_0,
        )

        restrictedToCompilerPhase = KotlinCompilerPhase.BACKEND_COMPILATION
    }

    compilerArgument {
        name = "Xlua-enable-array-range-checks"
        description = "Check Kotlin array indices and throw IndexOutOfBoundsException on out-of-range access.".asReleaseDependent()
        valueType = BooleanType.defaultFalse

        lifecycle(
            introducedVersion = KotlinReleaseVersion.v2_5_0,
        )
        restrictedToCompilerPhase = KotlinCompilerPhase.BACKEND_COMPILATION
    }

    @OptIn(ExperimentalArgumentApi::class)
    compilerArgument {
        name = "libraries"
        description = "Paths to common metadata and Kotlin/Lua libraries, separated by the system path separator.".asReleaseDependent()
        valueType = StringType.defaultNull
        valueDescription = "<path>".asReleaseDependent()
        argumentType = SearchPathType.defaultNull

        lifecycle(
            introducedVersion = KotlinReleaseVersion.v2_5_0,
        )
    }
}
