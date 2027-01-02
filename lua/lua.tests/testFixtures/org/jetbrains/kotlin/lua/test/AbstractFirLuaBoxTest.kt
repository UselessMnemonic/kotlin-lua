/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.lua.test

import org.jetbrains.kotlin.cli.common.arguments.allowTestsOnlyLanguageFeatures
import org.jetbrains.kotlin.lua.config.LuaTarget
import org.jetbrains.kotlin.platform.lua.LuaPlatforms
import org.jetbrains.kotlin.test.TargetBackend
import org.jetbrains.kotlin.test.backend.BlackBoxCodegenSuppressor
import org.jetbrains.kotlin.test.builders.TestConfigurationBuilder
import org.jetbrains.kotlin.test.model.DependencyKind
import org.jetbrains.kotlin.test.model.FrontendKinds
import org.jetbrains.kotlin.test.runners.AbstractKotlinCompilerWithTargetBackendTest
import org.jetbrains.kotlin.test.runners.UnspecifiedTargetBackend
import org.jetbrains.kotlin.test.services.CompilationStage
import org.jetbrains.kotlin.test.services.TestPhase
import org.jetbrains.kotlin.test.services.TestServices
import org.jetbrains.kotlin.test.services.sourceProviders.AdditionalDiagnosticsSourceFilesProvider
import org.jetbrains.kotlin.test.services.sourceProviders.CoroutineHelpersSourceFilesProvider

@OptIn(UnspecifiedTargetBackend::class)
abstract class AbstractFirLuaBoxTest(protected val target: LuaTarget) : AbstractKotlinCompilerWithTargetBackendTest(TargetBackend.LUA) {
    internal open fun createFacade(services: TestServices) = LuaCliFacade(services, target)

    override fun configure(builder: TestConfigurationBuilder) {
        allowTestsOnlyLanguageFeatures()
        with(builder) {
            globalDefaults {
                frontend = FrontendKinds.FIR
                targetPlatform = LuaPlatforms.defaultLuaPlatform
                artifactKind = LuaArtifact.Kind
                dependencyKind = DependencyKind.Binary
            }
            useAdditionalSourceProviders(
                ::AdditionalDiagnosticsSourceFilesProvider,
                ::CoroutineHelpersSourceFilesProvider,
                ::LuaLauncherSourceProvider,
            )
            useFailureSuppressors(::BlackBoxCodegenSuppressor)
            facadeStep(::createFacade)
            handlersStep(LuaArtifact.Kind, CompilationStage.FIRST, TestPhase.CODEGEN) {
                useHandlers({ services -> LuaBoxRunner(services, target) })
            }
        }
    }
}

abstract class AbstractFirLua51BoxTest : AbstractFirLuaBoxTest(LuaTarget.LUA_5_1)
abstract class AbstractFirLua53BoxTest : AbstractFirLuaBoxTest(LuaTarget.LUA_5_3)
abstract class AbstractFirLuauBoxTest : AbstractFirLuaBoxTest(LuaTarget.LUAU)
