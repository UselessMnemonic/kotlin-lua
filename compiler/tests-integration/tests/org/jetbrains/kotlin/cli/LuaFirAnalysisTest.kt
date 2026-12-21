/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.cli

import com.intellij.openapi.util.Disposer
import org.jetbrains.kotlin.CoreEnvironmentDeprecation
import org.jetbrains.kotlin.KtInMemoryTextSourceFile
import org.jetbrains.kotlin.backend.common.loadMetadataKlibs
import org.jetbrains.kotlin.cli.common.prepareLuaSessions
import org.jetbrains.kotlin.cli.jvm.compiler.KotlinCoreEnvironment
import org.jetbrains.kotlin.codegen.forTestCompile.ForTestCompileRuntime
import org.jetbrains.kotlin.config.*
import org.jetbrains.kotlin.diagnostics.impl.DiagnosticsCollectorImpl
import org.jetbrains.kotlin.fir.DependencyListForCliModule
import org.jetbrains.kotlin.fir.analysis.diagnostics.FirErrors
import org.jetbrains.kotlin.fir.declarations.DirectDeclarationsAccess
import org.jetbrains.kotlin.fir.declarations.FirNamedFunction
import org.jetbrains.kotlin.fir.expressions.FirFunctionCall
import org.jetbrains.kotlin.fir.expressions.FirReturnExpression
import org.jetbrains.kotlin.fir.pipeline.buildResolveAndCheckFirViaLightTree
import org.jetbrains.kotlin.fir.references.toResolvedNamedFunctionSymbol
import org.jetbrains.kotlin.fir.types.coneType
import org.jetbrains.kotlin.fir.types.isInt
import org.jetbrains.kotlin.fir.types.resolvedType
import org.jetbrains.kotlin.lua.config.LuaTarget
import org.jetbrains.kotlin.lua.config.luaTarget
import org.jetbrains.kotlin.name.Name
import org.jetbrains.kotlin.name.StandardClassIds
import org.jetbrains.kotlin.util.OperatorNameConventions
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class LuaFirAnalysisTest {
    private val disposable = Disposer.newDisposable()

    @BeforeEach
    @OptIn(CoreEnvironmentDeprecation::class)
    fun initializeParser() {
        KotlinCoreEnvironment.getOrCreateApplicationEnvironmentForTests(disposable, CompilerConfiguration.create())
    }

    @AfterEach
    fun dispose() {
        Disposer.dispose(disposable)
    }

    private fun analyze(
        target: LuaTarget,
        source: String,
        diagnostics: DiagnosticsCollectorImpl,
        commonSource: String? = null,
    ): List<FirNamedFunction> {
        val configuration = CompilerConfiguration.create().apply { luaTarget = target }
        val name = Name.special("<lua>")
        val paths = listOf(ForTestCompileRuntime.stdlibCommonForTests().absolutePath)
        val files = mutableListOf(KtInMemoryTextSourceFile("Seating.kt", "Seating.kt", source))
        if (commonSource != null) {
            files += KtInMemoryTextSourceFile("Common.kt", "Common.kt", commonSource)
            val common = HmppCliModule("commonMain", setOf("Common.kt"))
            val lua = HmppCliModule("luaMain", setOf("Seating.kt"))
            configuration.hmppModuleStructure = HmppCliModuleStructure(listOf(common, lua), mapOf(lua to listOf(common)), emptyMap(), emptyMap())
            configuration.languageVersionSettings = LanguageVersionSettingsImpl(
                LanguageVersion.LATEST_STABLE,
                ApiVersion.LATEST_STABLE,
                specificFeatures = mapOf(LanguageFeature.MultiPlatformProjects to LanguageFeature.State.ENABLED),
            )
        }
        val inputs = prepareLuaSessions(
            files = files,
            configuration = configuration,
            rootModuleName = name,
            resolvedLibraries = loadMetadataKlibs(paths, configuration).all,
            libraryList = DependencyListForCliModule.build(name) { dependencies(paths) },
            extensionRegistrars = emptyList(),
            isCommonSource = { it.name == "Common.kt" },
            fileBelongsToModule = { file, module -> configuration.hmppModuleStructure?.getModuleNameForSource(file.name) == module },
        )
        return inputs.map { input ->
            val output = buildResolveAndCheckFirViaLightTree(input.session, input.files, diagnostics, null)
            @OptIn(DirectDeclarationsAccess::class)
            output.fir.single().declarations.single() as FirNamedFunction
        }
    }

    @Test
    fun resolvesIntSubtraction() {
        for (target in LuaTarget.entries) {
            val diagnostics = DiagnosticsCollectorImpl()
            val function = analyze(target, "fun seatsLeft(capacity: Int, reserved: Int): Int = capacity - reserved", diagnostics).single()
            assertTrue(diagnostics.diagnostics.isEmpty(), "$target: ${diagnostics.diagnostics}")
            assertTrue(function.returnTypeRef.coneType.isInt)
            assertEquals(2, function.valueParameters.size)
            assertTrue(function.valueParameters.all { it.returnTypeRef.coneType.isInt })
            val result = function.body!!.statements.single() as FirReturnExpression
            val call = result.result as FirFunctionCall
            val symbol = requireNotNull(call.calleeReference.toResolvedNamedFunctionSymbol())
            assertEquals(StandardClassIds.Int, symbol.callableId.classId)
            assertEquals(OperatorNameConventions.MINUS, symbol.name)
            assertTrue(call.resolvedType.isInt)
        }
    }

    @Test
    fun resolvesCommonFunctionFromLuaSource() {
        for (target in LuaTarget.entries) {
            val diagnostics = DiagnosticsCollectorImpl()
            val [common, leaf] = analyze(
                target,
                "fun remaining(): Int = seatsLeft(12, 5)",
                diagnostics,
                commonSource = "fun seatsLeft(capacity: Int, reserved: Int): Int = capacity - reserved",
            )
            assertTrue(diagnostics.diagnostics.isEmpty(), "$target: ${diagnostics.diagnostics}")
            val result = leaf.body!!.statements.single() as FirReturnExpression
            val call = result.result as FirFunctionCall
            assertSame(common.symbol, call.calleeReference.toResolvedNamedFunctionSymbol())
        }
    }

    @Test
    fun reportsSourceErrors() {
        val cases = mapOf(
            "fun seatsLeft(): Int = missing" to FirErrors.UNRESOLVED_REFERENCE,
            "fun seatsLeft(): Int = true" to FirErrors.RETURN_TYPE_MISMATCH,
        )
        for (target in LuaTarget.entries) {
            for ([source, expected] in cases) {
                val diagnostics = DiagnosticsCollectorImpl()
                analyze(target, source, diagnostics)
                assertEquals(listOf(expected), diagnostics.diagnostics.map { it.factory }, "$target: $source")
            }
        }
    }
}
