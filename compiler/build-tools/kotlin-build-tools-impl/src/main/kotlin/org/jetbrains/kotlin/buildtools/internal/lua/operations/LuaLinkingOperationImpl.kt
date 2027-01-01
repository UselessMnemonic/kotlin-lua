/*
 * Copyright 2010-2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.buildtools.internal.lua.operations

import org.jetbrains.kotlin.buildtools.api.CompilationResult
import org.jetbrains.kotlin.buildtools.api.lua.operations.LuaLinkingOperation
import org.jetbrains.kotlin.buildtools.internal.*
import org.jetbrains.kotlin.buildtools.internal.arguments.LuaArgumentsImpl
import org.jetbrains.kotlin.buildtools.internal.arguments.absolutePathStringOrThrow
import org.jetbrains.kotlin.cli.common.CLICompiler
import org.jetbrains.kotlin.cli.common.arguments.K2LuaCompilerArguments
import org.jetbrains.kotlin.cli.lua.K2LuaCompiler
import org.jetbrains.kotlin.daemon.common.CompileService
import org.jetbrains.kotlin.daemon.common.IncrementalCompilationOptions
import java.nio.file.Path


internal class LuaLinkingOperationImpl private constructor(
    override val options: Options = Options(LuaLinkingOperation::class),
    override val klib: Path,
    override val destination: Path,
    compilerArguments: LuaArgumentsImpl = LuaArgumentsImpl(),
) : BaseCompilationOperationImpl<LuaArgumentsImpl, K2LuaCompilerArguments>(compilerArguments),
    LuaLinkingOperation, LuaLinkingOperation.Builder,
    DeepCopyable<LuaLinkingOperationImpl> {
    constructor(
        klib: Path,
        destination: Path,
        compilerArguments: LuaArgumentsImpl = LuaArgumentsImpl(),
    ) : this(
        options = Options(LuaLinkingOperation::class),
        klib = klib,
        destination = destination,
        compilerArguments = compilerArguments,
    ) {
        initializeOptions(this::class, options)
    }

    override fun toBuilder(): LuaLinkingOperation.Builder = deepCopy()

    override fun deepCopy(): LuaLinkingOperationImpl {
        return LuaLinkingOperationImpl(
            options.deepCopy(),
            klib,
            destination,
            compilerArguments.deepCopy(),
        )
    }

    @UseFromImplModuleRestricted
    override fun <V> get(key: LuaLinkingOperation.Option<V>): V = options[key]

    @UseFromImplModuleRestricted
    override fun <V> set(key: LuaLinkingOperation.Option<V>, value: V) {
        checkOptionIsAvailableForVersion(key)
        options[key] = value
    }

    override fun build(): LuaLinkingOperation = deepCopy()

    override fun getRootProjectDir(): Path? {
        return null
    }

    override fun createAndPrepareCompilerArguments(): K2LuaCompilerArguments =
        compilerArguments.toCompilerArguments().also { compilerArguments ->
            compilerArguments.outputFile = destination.absolutePathStringOrThrow()
            compilerArguments.includes = klib.absolutePathStringOrThrow()
        }

    override val targetPlatform: CompileService.TargetPlatform = CompileService.TargetPlatform.LUA

    override fun getIcOptionsOrNull(
        reportCategories: Array<Int>,
        reportSeverity: Int,
        requestedCompilationResults: Array<Int>,
        arguments: K2LuaCompilerArguments,
    ): IncrementalCompilationOptions? {
        return null
    }

    override fun shouldCompileIncrementally(): Boolean {
        return false
    }

    override fun createCompiler(): CLICompiler<K2LuaCompilerArguments> {
        return K2LuaCompiler()
    }

    override fun K2LuaCompilerArguments.addSources() {}

    override fun compileIncrementallyInProcess(
        arguments: K2LuaCompilerArguments,
        loggerAdapter: KotlinLoggerMessageCollectorAdapter,
        executionContext: ExecutionContext
    ): CompilationResult {
        error("Linking doesn't support incremental compilation")
    }
}
