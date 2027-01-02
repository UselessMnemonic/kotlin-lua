/*
 * Copyright 2010-2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.compilerRunner.btapi.lua

import org.jetbrains.kotlin.buildtools.api.arguments.ExperimentalCompilerArgument
import org.jetbrains.kotlin.buildtools.api.lua.IncrementalModule
import org.jetbrains.kotlin.buildtools.api.lua.LuaHistoryBasedIncrementalCompilationConfiguration
import org.jetbrains.kotlin.buildtools.api.lua.operations.LuaKlibCompilationOperation
import org.jetbrains.kotlin.compilerRunner.IncrementalCompilationEnvironment
import org.jetbrains.kotlin.compilerRunner.btapi.IncrementalConfigurationStrategy
import org.jetbrains.kotlin.compilerRunner.btapi.setupBaseIncrementalConfiguration
import org.jetbrains.kotlin.incremental.IncrementalModuleInfo
import java.nio.file.Path

internal class LuaKlibIncrementalConfigurationStrategy(
    val icEnv: IncrementalCompilationEnvironment,
    val incrementalModuleInfo: IncrementalModuleInfo?,
    val outputDirs: List<Path>,
) :
    IncrementalConfigurationStrategy<LuaKlibCompilationOperation.Builder> {
    @OptIn(ExperimentalCompilerArgument::class)
    override fun configureIncrementalCompilationConfiguration(buildOperation: LuaKlibCompilationOperation.Builder) {
        buildOperation[LuaKlibCompilationOperation.INCREMENTAL_COMPILATION] =
            buildOperation.historyBasedIcConfigurationBuilder(
                icEnv.rootProjectDir.toPath(),
                icEnv.workingDir.toPath(),
                icEnv.changedFiles,
                incrementalModuleInfo?.let {
                    it.dirToModule.map { (dir, module) ->
                        IncrementalModule(
                            module.name,
                            dir.toPath(),
                            module.buildDir.toPath(),
                            module.buildHistoryFile.parentFile.toPath()
                        )
                    }
                } ?: emptyList()).apply {
                setupBaseIncrementalConfiguration(icEnv, outputDirs.toSet())
                this[LuaHistoryBasedIncrementalCompilationConfiguration.ROOT_PROJECT_BUILD_DIR] =
                    incrementalModuleInfo?.rootProjectBuildDir?.toPath()
                this[LuaHistoryBasedIncrementalCompilationConfiguration.HISTORY_FILE_DIR] =
                    icEnv.multiModuleICSettings.buildHistoryFile.parentFile.toPath()
            }.build()
    }
}
