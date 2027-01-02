/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.cli.pipeline.lua

import org.jetbrains.kotlin.backend.common.serialization.KotlinFileSerializedData
import org.jetbrains.kotlin.cli.common.ExitCode
import org.jetbrains.kotlin.cli.pipeline.Fir2IrPipelineArtifact
import org.jetbrains.kotlin.cli.pipeline.FrontendPipelineArtifact
import org.jetbrains.kotlin.cli.pipeline.PipelineArtifactWithExitCode
import org.jetbrains.kotlin.config.CompilerConfiguration
import org.jetbrains.kotlin.fir.pipeline.AllModulesFrontendOutput
import org.jetbrains.kotlin.fir.pipeline.Fir2IrActualizedResult
import org.jetbrains.kotlin.ir.backend.lua.LuaBackendContext
import org.jetbrains.kotlin.ir.backend.lua.runtime.LuaRuntimeIntrinsic
import org.jetbrains.kotlin.ir.backend.lua.transformers.irToLua.LuaProgram
import org.jetbrains.kotlin.ir.declarations.IrModuleFragment
import org.jetbrains.kotlin.ir.symbols.IrSimpleFunctionSymbol
import org.jetbrains.kotlin.library.KotlinLibrary

internal data class LuaFrontendPipelineArtifact(
    override val frontendOutput: AllModulesFrontendOutput,
    override val configuration: CompilerConfiguration,
    val libraries: List<KotlinLibrary>,
    val cleanFiles: List<KotlinFileSerializedData>,
) : FrontendPipelineArtifact() {
    @CliPipelineInternals(OPT_IN_MESSAGE)
    override fun withCompilerConfiguration(newConfiguration: CompilerConfiguration): LuaFrontendPipelineArtifact {
        return copy(configuration = newConfiguration)
    }

    override fun withNewFrontendOutputImpl(newFrontendOutput: AllModulesFrontendOutput): LuaFrontendPipelineArtifact {
        return copy(frontendOutput = newFrontendOutput)
    }
}

internal data class LuaFir2IrPipelineArtifact(
    override val result: Fir2IrActualizedResult,
    val frontendOutput: AllModulesFrontendOutput,
    override val configuration: CompilerConfiguration,
    val libraries: List<KotlinLibrary>,
    val cleanFiles: List<KotlinFileSerializedData>,
) : Fir2IrPipelineArtifact() {
    @CliPipelineInternals(OPT_IN_MESSAGE)
    override fun withCompilerConfiguration(newConfiguration: CompilerConfiguration): LuaFir2IrPipelineArtifact {
        return copy(configuration = newConfiguration)
    }
}

data class LuaLinkedIrPipelineArtifact(
    val mainModule: IrModuleFragment,
    val dependencies: List<IrModuleFragment>,
    val backendContext: LuaBackendContext,
    val runtimeFunctions: Map<LuaRuntimeIntrinsic, IrSimpleFunctionSymbol>,
    val appendResults: IrSimpleFunctionSymbol?,
    override val configuration: CompilerConfiguration,
) : PipelineArtifactWithExitCode() {
    override val exitCode: ExitCode get() = ExitCode.OK

    @CliPipelineInternals(OPT_IN_MESSAGE)
    override fun withCompilerConfiguration(newConfiguration: CompilerConfiguration): LuaLinkedIrPipelineArtifact {
        return copy(configuration = newConfiguration)
    }
}

data class LuaBackendPipelineArtifact(
    val program: LuaProgram,
    override val configuration: CompilerConfiguration,
) : PipelineArtifactWithExitCode() {
    override val exitCode: ExitCode get() = ExitCode.OK

    @CliPipelineInternals(OPT_IN_MESSAGE)
    override fun withCompilerConfiguration(newConfiguration: CompilerConfiguration): LuaBackendPipelineArtifact {
        return copy(configuration = newConfiguration)
    }
}
