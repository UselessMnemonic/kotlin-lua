/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.cli.pipeline.lua

import org.jetbrains.kotlin.backend.common.extensions.IrGenerationExtension
import org.jetbrains.kotlin.builtins.DefaultBuiltIns
import org.jetbrains.kotlin.cli.common.diagnosticsCollector
import org.jetbrains.kotlin.cli.pipeline.CheckCompilationErrors
import org.jetbrains.kotlin.cli.pipeline.PerformanceNotifications
import org.jetbrains.kotlin.cli.pipeline.PipelinePhase
import org.jetbrains.kotlin.compiler.plugin.getCompilerExtensions
import org.jetbrains.kotlin.fir.backend.Fir2IrConfiguration
import org.jetbrains.kotlin.fir.backend.Fir2IrExtensions
import org.jetbrains.kotlin.fir.backend.Fir2IrVisibilityConverter
import org.jetbrains.kotlin.fir.pipeline.convertToIrAndActualize
import org.jetbrains.kotlin.ir.backend.lua.LuaManglerIr
import org.jetbrains.kotlin.ir.backend.lua.LuaStatementOrigin
import org.jetbrains.kotlin.ir.expressions.IrExpression
import org.jetbrains.kotlin.ir.expressions.impl.IrCompositeImpl
import org.jetbrains.kotlin.ir.types.IrTypeSystemContextImpl

internal object LuaFir2IrPipelinePhase : PipelinePhase<LuaFrontendPipelineArtifact, LuaFir2IrPipelineArtifact>(
    name = "LuaFir2IrPipelinePhase",
    preActions = setOf(PerformanceNotifications.TranslationToIrStarted),
    postActions = setOf(PerformanceNotifications.TranslationToIrFinished, CheckCompilationErrors.CheckDiagnosticCollector),
) {
    override fun executePhase(input: LuaFrontendPipelineArtifact): LuaFir2IrPipelineArtifact {
        val (frontendOutput, configuration) = input
        val result = frontendOutput.convertToIrAndActualize(
            LuaFir2IrExtensions,
            Fir2IrConfiguration.forKlibCompilation(configuration, configuration.diagnosticsCollector),
            configuration.getCompilerExtensions(IrGenerationExtension),
            irMangler = LuaManglerIr,
            visibilityConverter = Fir2IrVisibilityConverter.Default,
            kotlinBuiltIns = DefaultBuiltIns.Instance,
            typeSystemContextProvider = ::IrTypeSystemContextImpl,
            createSpecialAnnotationsProvider = null,
            extraActualDeclarationExtractorsInitializer = { emptyList() },
        )
        return LuaFir2IrPipelineArtifact(result, frontendOutput, configuration, input.libraries, input.cleanFiles)
    }
}

private object LuaFir2IrExtensions : Fir2IrExtensions by Fir2IrExtensions.Default {
    override fun convertDynamicSpreadArgument(argument: IrExpression): IrExpression =
        IrCompositeImpl(argument.startOffset, argument.endOffset, argument.type, LuaStatementOrigin.DYNAMIC_SPREAD).apply {
            statements.add(argument)
        }
}
