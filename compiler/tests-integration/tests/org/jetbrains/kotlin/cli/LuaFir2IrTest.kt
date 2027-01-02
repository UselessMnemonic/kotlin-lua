/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.cli

import com.intellij.openapi.util.Disposer
import org.jetbrains.kotlin.cli.common.ExitCode
import org.jetbrains.kotlin.cli.common.arguments.K2LuaCompilerArguments
import org.jetbrains.kotlin.cli.common.messages.MessageCollector
import org.jetbrains.kotlin.cli.lua.K2LuaCompiler
import org.jetbrains.kotlin.cli.pipeline.lua.LuaCliPipeline
import org.jetbrains.kotlin.cli.pipeline.lua.LuaLinkedIrPipelineArtifact
import org.jetbrains.kotlin.codegen.forTestCompile.ForTestCompileRuntime
import org.jetbrains.kotlin.config.Services
import org.jetbrains.kotlin.ir.declarations.IrSimpleFunction
import org.jetbrains.kotlin.ir.declarations.IrTypeAlias
import org.jetbrains.kotlin.ir.expressions.IrBlockBody
import org.jetbrains.kotlin.ir.expressions.IrCall
import org.jetbrains.kotlin.ir.expressions.IrReturn
import org.jetbrains.kotlin.ir.symbols.UnsafeDuringIrConstructionAPI
import org.jetbrains.kotlin.ir.types.isInt
import org.jetbrains.kotlin.lua.config.LuaTarget
import org.jetbrains.kotlin.lua.config.luaTarget
import org.jetbrains.kotlin.util.OperatorNameConventions
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class LuaFir2IrTest {
    @Test
    @OptIn(UnsafeDuringIrConstructionAPI::class)
    fun actualizesCallsInCommonCode(@TempDir directory: File) {
        val common = directory.resolve("Common.kt").apply {
            writeText("""
                typealias SeatCount = Int
                expect fun reservationCount(): Int
                fun seatsLeft(capacity: SeatCount): SeatCount = capacity - reservationCount()
            """.trimIndent())
        }
        val leaf = directory.resolve("Seats.kt").apply { writeText("actual fun reservationCount(): Int = 2") }
        withLuaIr(configure = {
            multiPlatform = true
            commonSources = arrayOf(common.path)
            freeArgs = listOf(common.path, leaf.path)
        }) { output ->
            val declarations = output.mainModule.files.flatMap { it.declarations }
            assertTrue(declarations.none { it is IrTypeAlias })
            val functions = declarations.filterIsInstance<IrSimpleFunction>()
            val actual = functions.single { it.name.asString() == "reservationCount" }
            assertFalse(actual.isExpect)
            val seatsLeft = functions.single { it.name.asString() == "seatsLeft" }
            assertTrue(seatsLeft.parameters.single().type.isInt())
            assertTrue(seatsLeft.returnType.isInt())
            val result = (seatsLeft.body as IrBlockBody).statements.single() as IrReturn
            val minus = result.value as IrCall
            assertEquals(OperatorNameConventions.MINUS, minus.symbol.owner.name)
            assertTrue(minus.type.isInt())
            val count = minus.arguments.filterIsInstance<IrCall>().single()
            assertSame(actual.symbol, count.symbol)
        }
    }

    @Test
    @OptIn(UnsafeDuringIrConstructionAPI::class)
    fun resolvesRuntimeDeclaration() {
        val source = File("libraries/stdlib/lua/runtime/varargs.kt")
        withLuaIr(configure = {
            allowKotlinPackage = true
            freeArgs = listOf(source.absolutePath)
        }) { output ->
            val symbols = output.backendContext.symbols
            assertTrue(symbols.coroutineContextGetter.isBound)
            val helper = output.mainModule.files.single().declarations.filterIsInstance<IrSimpleFunction>()
                .single { it.name.asString() == "appendResults" }
            assertNotNull(helper.body)
            assertSame(helper.symbol, symbols.appendResults)
        }
    }

    private fun withLuaIr(
        configure: K2LuaCompilerArguments.() -> Unit,
        checkIr: (LuaLinkedIrPipelineArtifact) -> Unit,
    ) {
        for (target in LuaTarget.entries) {
            val compiler = K2LuaCompiler()
            val arguments = compiler.createArguments().apply {
                luaTarget = target.description
                libraries = ForTestCompileRuntime.stdlibCommonForTests().absolutePath
                configure()
                verifyIr = "error"
            }
            val disposable = Disposer.newDisposable()
            try {
                val result = LuaCliPipeline(compiler.defaultPerformanceManager).executeAndReturnPipeLineArtifact(
                    arguments, Services.EMPTY, MessageCollector.NONE, disposable,
                )
                assertEquals(ExitCode.OK, result.exitCode)
                val output = result as LuaLinkedIrPipelineArtifact
                assertEquals(target, output.configuration.luaTarget)
                checkIr(output)
            } finally {
                Disposer.dispose(disposable)
            }
        }
    }
}
