/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.cli.pipeline.lua

import org.jetbrains.kotlin.backend.common.CompilationException
import org.jetbrains.kotlin.cli.CliDiagnostics.COMPILER_ARGUMENTS_ERROR
import org.jetbrains.kotlin.cli.common.reportCompilationException
import org.jetbrains.kotlin.cli.pipeline.CheckCompilationErrors
import org.jetbrains.kotlin.cli.pipeline.PerformanceNotifications
import org.jetbrains.kotlin.cli.pipeline.PipelinePhase
import org.jetbrains.kotlin.cli.report
import org.jetbrains.kotlin.ir.backend.lua.LuaBackendContext
import org.jetbrains.kotlin.ir.backend.lua.LuaIrLinker
import org.jetbrains.kotlin.ir.backend.lua.lowerIr
import org.jetbrains.kotlin.ir.backend.lua.runtime.LuaExceptionClass
import org.jetbrains.kotlin.library.components.ir
import org.jetbrains.kotlin.lua.config.includes
import java.io.File

internal object LuaIrLoweringPipelinePhase : PipelinePhase<LuaFir2IrPipelineArtifact, LuaFir2IrPipelineArtifact>(
    name = "LuaIrLoweringPipelinePhase",
    preActions = setOf(PerformanceNotifications.IrLoweringStarted),
    postActions = setOf(PerformanceNotifications.IrLoweringFinished, CheckCompilationErrors.CheckDiagnosticCollector),
) {
    override fun executePhase(input: LuaFir2IrPipelineArtifact): LuaFir2IrPipelineArtifact? {
        val (result, configuration) = input
        val included = configuration.includes?.let { path ->
            val library = input.libraries.singleOrNull { it.path.toFile().canonicalFile == File(path).canonicalFile }
            if (library?.ir == null) {
                configuration.report(COMPILER_ARGUMENTS_ERROR, "Expected a Kotlin/Lua KLIB with IR for -Xinclude: $path")
                return null
            }
            library
        }
        var mainModule = input.mainModule
        var lateinitThrower = input.symbols.lateinitThrower
        var appendResults = input.symbols.appendResults
        var runtimeFunctions = input.symbols.runtimeFunctions
        val dependencies = if (input.libraries.any { it.ir != null }) {
            val linker = LuaIrLinker(
                configuration, result.irBuiltIns, result.pluginContext.finderForBuiltins(), input.symbols.intrinsicFunctions,
            )
            val modules = linker.link(
                mainModule, input.libraries, included,
                LuaExceptionClass.entries.map { it.classId } + LuaBackendContext.sharedVariableBoxId,
                input.symbols::testFunctions,
            ) { reachable ->
                listOfNotNull(appendResults, lateinitThrower) + input.symbols.requiredRuntimeFunctions(reachable)
            }
            lateinitThrower = lateinitThrower?.let(linker::linkedFunction)
            appendResults = appendResults?.let(linker::linkedFunction)
            runtimeFunctions = runtimeFunctions.mapNotNull { [key, stub] -> linker.linkedFunction(stub)?.let { key to it } }.toMap()
            mainModule = modules.main
            modules.dependencies
        } else emptyList()
        val context = LuaBackendContext(
            configuration, input.symbols, result.components.configuration.diagnosticReporter, dependencies, lateinitThrower,
        )
        try {
            context.lowerIr(dependencies + mainModule)
        } catch (e: CompilationException) {
            configuration.reportCompilationException(e)
            return null
        }
        return input.copy(mainModule = mainModule, dependencies = dependencies, appendResults = appendResults, runtimeFunctions = runtimeFunctions)
    }
}
