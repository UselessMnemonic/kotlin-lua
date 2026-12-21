/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.cli.lua

import org.jetbrains.kotlin.cli.common.CLICompiler
import org.jetbrains.kotlin.cli.common.ExitCode
import org.jetbrains.kotlin.cli.common.arguments.K2LuaCompilerArguments
import org.jetbrains.kotlin.cli.common.messages.CompilerMessageSeverity
import org.jetbrains.kotlin.cli.common.messages.MessageCollector
import org.jetbrains.kotlin.cli.pipeline.lua.LuaCliPipeline
import org.jetbrains.kotlin.config.Services
import org.jetbrains.kotlin.metadata.deserialization.MetadataVersion
import org.jetbrains.kotlin.platform.lua.LuaPlatforms

class K2LuaCompiler : CLICompiler<K2LuaCompilerArguments>() {
    override val platform get() = LuaPlatforms.defaultLuaPlatform

    override fun createArguments() = K2LuaCompilerArguments()

    override fun executableScriptFileName(): String = "kotlinc-lua"

    override fun createMetadataVersion(versionArray: IntArray) = MetadataVersion(*versionArray)

    override fun doExecutePhased(
        arguments: K2LuaCompilerArguments,
        services: Services,
        basicMessageCollector: MessageCollector,
    ): ExitCode {
        // The common pipeline writes performance reports even when compilation fails.
        if (arguments.dumpPerf != null) {
            basicMessageCollector.report(CompilerMessageSeverity.ERROR, "-Xdump-perf is not supported by Kotlin/Lua yet.")
            return ExitCode.COMPILATION_ERROR
        }

        val result = LuaCliPipeline(defaultPerformanceManager).execute(arguments, services, basicMessageCollector)
        if (result != ExitCode.OK || arguments.outputFile != null || arguments.version && arguments.freeArgs.isEmpty()) return result

        basicMessageCollector.report(CompilerMessageSeverity.ERROR, "Specify the output script with -output <file>.")
        return ExitCode.COMPILATION_ERROR
    }

    companion object {
        @JvmStatic
        fun main(args: Array<String>) {
            doMain(K2LuaCompiler(), args)
        }
    }
}
