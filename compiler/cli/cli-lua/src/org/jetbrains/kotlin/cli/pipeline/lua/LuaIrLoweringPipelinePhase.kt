/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.cli.pipeline.lua

import org.jetbrains.kotlin.backend.common.CompilationException
import org.jetbrains.kotlin.cli.common.reportCompilationException
import org.jetbrains.kotlin.cli.pipeline.CheckCompilationErrors
import org.jetbrains.kotlin.cli.pipeline.PerformanceNotifications
import org.jetbrains.kotlin.cli.pipeline.PipelinePhase
import org.jetbrains.kotlin.ir.backend.lua.LuaBackendContext
import org.jetbrains.kotlin.ir.backend.lua.LuaIrLinker
import org.jetbrains.kotlin.ir.backend.lua.lowerIr
import org.jetbrains.kotlin.ir.backend.lua.runtime.LuaExceptionClass
import org.jetbrains.kotlin.library.components.ir

internal object LuaIrLoweringPipelinePhase : PipelinePhase<LuaFir2IrPipelineArtifact, LuaFir2IrPipelineArtifact>(
    name = "LuaIrLoweringPipelinePhase",
    preActions = setOf(PerformanceNotifications.IrLoweringStarted),
    postActions = setOf(PerformanceNotifications.IrLoweringFinished, CheckCompilationErrors.CheckDiagnosticCollector),
) {
    override fun executePhase(input: LuaFir2IrPipelineArtifact): LuaFir2IrPipelineArtifact? {
        val (result, configuration) = input
        var lateinitThrower = input.symbols.lateinitThrower
        var appendResults = input.symbols.appendResults
        var runtimeFunctions = input.symbols.runtimeFunctions
        val dependencies = if (input.libraries.any { it.ir != null }) {
            val linker = LuaIrLinker(
                configuration, result.irBuiltIns, result.pluginContext.finderForBuiltins(), input.symbols.intrinsicFunctions,
            )
            val modules = linker.link(
                result.irModuleFragment, input.libraries, LuaExceptionClass.entries.map { it.classId } + LuaBackendContext.sharedVariableBoxId,
            ) { reachable ->
                listOfNotNull(appendResults, lateinitThrower) + input.symbols.requiredRuntimeFunctions(reachable)
            }
            lateinitThrower = lateinitThrower?.let(linker::linkedFunction)
            appendResults = appendResults?.let(linker::linkedFunction)
            runtimeFunctions = runtimeFunctions.mapNotNull { [key, stub] -> linker.linkedFunction(stub)?.let { key to it } }.toMap()
            modules
        } else emptyList()
        val context = LuaBackendContext(
            configuration, input.symbols, result.components.configuration.diagnosticReporter, dependencies, lateinitThrower,
        )
        try {
            context.lowerIr(dependencies + result.irModuleFragment)
        } catch (e: CompilationException) {
            configuration.reportCompilationException(e)
            return null
        }
        return input.copy(dependencies = dependencies, appendResults = appendResults, runtimeFunctions = runtimeFunctions)
    }
}
