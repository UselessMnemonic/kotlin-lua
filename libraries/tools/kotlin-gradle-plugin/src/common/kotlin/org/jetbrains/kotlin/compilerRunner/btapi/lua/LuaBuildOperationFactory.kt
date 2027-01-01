/*
 * Copyright 2010-2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.compilerRunner.btapi.lua

import org.jetbrains.kotlin.buildtools.api.DelicateBuildToolsApi
import org.jetbrains.kotlin.buildtools.api.KotlinToolchains
import org.jetbrains.kotlin.buildtools.api.lua.LuaPlatformToolchain.Companion.lua
import org.jetbrains.kotlin.buildtools.api.lua.operations.LuaKlibCompilationOperation
import org.jetbrains.kotlin.buildtools.api.lua.operations.LuaLinkingOperation
import org.jetbrains.kotlin.cli.common.arguments.K2LuaCompilerArguments
import org.jetbrains.kotlin.cli.common.arguments.parseCommandLineArguments
import org.jetbrains.kotlin.compilerRunner.btapi.BuildOperationFactory
import org.jetbrains.kotlin.compilerRunner.btapi.extractSourceFiles
import org.jetbrains.kotlin.compilerRunner.toArgumentStrings
import kotlin.io.path.Path

internal class LuaKlibBuildOperationFactory(private val compilerArgs: List<String>) :
    BuildOperationFactory<LuaKlibCompilationOperation.Builder> {
    override fun createOperation(kotlinToolchains: KotlinToolchains): LuaKlibCompilationOperation.Builder {
        val args = parseCommandLineArguments<K2LuaCompilerArguments>(compilerArgs)
        val destination = Path(requireNotNull(args.outputFile))
        val builder = kotlinToolchains.lua.luaKlibCompilationOperationBuilder(extractSourceFiles(args.freeArgs), destination)
        args.outputFile = null
        // Re-serialize without GradleCompilerRunner's free-argument separator, as for JS and Wasm.
        @OptIn(DelicateBuildToolsApi::class)
        builder.compilerArguments.applyCommandLineArguments(args.toArgumentStrings(allowArgFileInValues = false))
        return builder
    }
}

internal class LuaLinkingBuildOperationFactory(private val compilerArgs: List<String>) :
    BuildOperationFactory<LuaLinkingOperation.Builder> {
    override fun createOperation(kotlinToolchains: KotlinToolchains): LuaLinkingOperation.Builder {
        val args = parseCommandLineArguments<K2LuaCompilerArguments>(compilerArgs)
        val destination = Path(requireNotNull(args.outputFile))
        val klib = Path(requireNotNull(args.includes))
        val builder = kotlinToolchains.lua.luaLinkingOperationBuilder(klib, destination)
        args.outputFile = null
        args.includes = null
        @OptIn(DelicateBuildToolsApi::class)
        builder.compilerArguments.applyCommandLineArguments(args.toArgumentStrings(allowArgFileInValues = false))
        return builder
    }
}
