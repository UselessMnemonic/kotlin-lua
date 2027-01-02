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
import org.jetbrains.kotlin.ir.backend.lua.lowerIr

internal object LuaIrLoweringPipelinePhase : PipelinePhase<LuaLinkedIrPipelineArtifact, LuaLinkedIrPipelineArtifact>(
    name = "LuaIrLoweringPipelinePhase",
    preActions = setOf(PerformanceNotifications.IrLoweringStarted),
    postActions = setOf(PerformanceNotifications.IrLoweringFinished, CheckCompilationErrors.CheckDiagnosticCollector),
) {
    override fun executePhase(input: LuaLinkedIrPipelineArtifact): LuaLinkedIrPipelineArtifact? {
        try {
            input.backendContext.lowerIr(input.dependencies + input.mainModule)
        } catch (e: CompilationException) {
            input.configuration.reportCompilationException(e)
            return null
        }
        return input
    }
}
