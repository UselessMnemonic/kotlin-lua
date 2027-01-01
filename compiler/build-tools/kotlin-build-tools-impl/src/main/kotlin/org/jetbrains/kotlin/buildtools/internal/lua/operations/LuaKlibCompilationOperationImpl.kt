/*
 * Copyright 2010-2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.buildtools.internal.lua.operations

import org.jetbrains.kotlin.buildtools.api.CompilationResult
import org.jetbrains.kotlin.buildtools.api.lua.operations.LuaKlibCompilationOperation
import org.jetbrains.kotlin.buildtools.internal.*
import org.jetbrains.kotlin.buildtools.internal.arguments.LuaArgumentsImpl
import org.jetbrains.kotlin.buildtools.internal.arguments.absolutePathStringOrThrow
import org.jetbrains.kotlin.cli.common.CLICompiler
import org.jetbrains.kotlin.cli.common.arguments.K2LuaCompilerArguments
import org.jetbrains.kotlin.cli.lua.K2LuaCompiler
import org.jetbrains.kotlin.daemon.common.CompileService
import org.jetbrains.kotlin.daemon.common.IncrementalCompilationOptions
import java.nio.file.Path


internal class LuaKlibCompilationOperationImpl private constructor(
    override val options: Options = Options(LuaKlibCompilationOperation::class),
    override val sources: List<Path>,
    override val destination: Path,
    compilerArguments: LuaArgumentsImpl = LuaArgumentsImpl(),
) : BaseCompilationOperationImpl<LuaArgumentsImpl, K2LuaCompilerArguments>(compilerArguments),
    LuaKlibCompilationOperation, LuaKlibCompilationOperation.Builder,
    DeepCopyable<LuaKlibCompilationOperationImpl> {
    constructor(
        sources: List<Path>,
        destination: Path,
        compilerArguments: LuaArgumentsImpl = LuaArgumentsImpl(),
    ) : this(
        options = Options(LuaKlibCompilationOperation::class),
        sources = sources.toList(),
        destination = destination,
        compilerArguments = compilerArguments,
    ) {
        initializeOptions(this::class, options)
    }

    override fun toBuilder(): LuaKlibCompilationOperation.Builder = deepCopy()

    override fun deepCopy(): LuaKlibCompilationOperationImpl {
        return LuaKlibCompilationOperationImpl(
            options.deepCopy(),
            sources,
            destination,
            compilerArguments.deepCopy(),
        )
    }

    @UseFromImplModuleRestricted
    override fun <V> get(key: LuaKlibCompilationOperation.Option<V>): V = options[key]

    @UseFromImplModuleRestricted
    override fun <V> set(key: LuaKlibCompilationOperation.Option<V>, value: V) {
        checkOptionIsAvailableForVersion(key)
        options[key] = value
    }

    override fun build(): LuaKlibCompilationOperation = deepCopy()

    override fun getRootProjectDir(): Path? {
        return null
    }

    override fun createAndPrepareCompilerArguments(): K2LuaCompilerArguments =
        compilerArguments.toCompilerArguments().also { compilerArguments ->
            compilerArguments.outputFile = destination.absolutePathStringOrThrow()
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

    override fun K2LuaCompilerArguments.addSources() {
        freeArgs += sources.map { it.absolutePathStringOrThrow() }
    }

    override fun compileIncrementallyInProcess(
        arguments: K2LuaCompilerArguments,
        loggerAdapter: KotlinLoggerMessageCollectorAdapter,
        executionContext: ExecutionContext
    ): CompilationResult {
        error("Kotlin/Lua KLIB compilation does not support incremental compilation")
    }
}
