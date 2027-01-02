/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.cli.pipeline.lua

import org.jetbrains.kotlin.cli.CliDiagnostics.COMPILER_ARGUMENTS_ERROR
import org.jetbrains.kotlin.cli.pipeline.CheckCompilationErrors
import org.jetbrains.kotlin.cli.pipeline.PerformanceNotifications
import org.jetbrains.kotlin.cli.pipeline.PipelinePhase
import org.jetbrains.kotlin.cli.report
import org.jetbrains.kotlin.ir.backend.lua.BackendLuaSymbols
import org.jetbrains.kotlin.ir.backend.lua.LuaBackendContext
import org.jetbrains.kotlin.ir.backend.lua.LuaIrLinker
import org.jetbrains.kotlin.ir.backend.lua.runtime.LuaExceptionClass
import org.jetbrains.kotlin.library.components.ir
import org.jetbrains.kotlin.lua.config.includes
import java.io.File

internal object LuaIrLinkingPipelinePhase : PipelinePhase<LuaFir2IrPipelineArtifact, LuaLinkedIrPipelineArtifact>(
    name = "LuaIrLinkingPipelinePhase",
    preActions = setOf(PerformanceNotifications.IrLinkingStarted),
    postActions = setOf(PerformanceNotifications.IrLinkingFinished, CheckCompilationErrors.CheckDiagnosticCollector),
) {
    override fun executePhase(input: LuaFir2IrPipelineArtifact): LuaLinkedIrPipelineArtifact? {
        val (result, configuration) = input
        val included = configuration.includes?.let { path ->
            val library = input.libraries.singleOrNull { it.path.toFile().canonicalFile == File(path).canonicalFile }
            if (library?.ir == null) {
                configuration.report(COMPILER_ARGUMENTS_ERROR, "Expected a Kotlin/Lua KLIB with IR for -Xinclude: $path")
                return null
            }
            library
        }
        val finder = result.pluginContext.finderForBuiltins()
        val symbols = BackendLuaSymbols(result.irBuiltIns, finder)
        var mainModule = result.irModuleFragment
        var lateinitThrower = symbols.lateinitThrower
        var appendResults = symbols.appendResults
        var runtimeFunctions = symbols.runtimeFunctions
        val dependencies = if (input.libraries.any { it.ir != null }) {
            val linker = LuaIrLinker(
                configuration, result.irBuiltIns, finder, symbols.intrinsicFunctions,
            )
            val modules = linker.link(
                mainModule, input.libraries, included,
                LuaExceptionClass.entries.map { it.classId } + LuaBackendContext.sharedVariableBoxId,
                symbols::testFunctions,
            ) { reachable ->
                listOfNotNull(appendResults, lateinitThrower) + symbols.requiredRuntimeFunctions(reachable)
            }
            lateinitThrower = lateinitThrower?.let(linker::linkedFunction)
            appendResults = appendResults?.let(linker::linkedFunction)
            runtimeFunctions = runtimeFunctions.mapNotNull { [key, stub] -> linker.linkedFunction(stub)?.let { key to it } }.toMap()
            mainModule = modules.main
            modules.dependencies
        } else emptyList()
        val context = LuaBackendContext(
            configuration, symbols, result.components.configuration.diagnosticReporter, dependencies, lateinitThrower,
        )
        return LuaLinkedIrPipelineArtifact(mainModule, dependencies, context, runtimeFunctions, appendResults, configuration)
    }
}
