/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.cli

import com.intellij.openapi.util.Disposer
import org.jetbrains.kotlin.cli.common.messages.GroupingMessageCollector
import org.jetbrains.kotlin.cli.common.messages.MessageCollector
import org.jetbrains.kotlin.cli.lua.K2LuaCompiler
import org.jetbrains.kotlin.cli.pipeline.ArgumentsPipelineArtifact
import org.jetbrains.kotlin.cli.pipeline.Fir2IrPipelineArtifact
import org.jetbrains.kotlin.cli.pipeline.PipelineContext
import org.jetbrains.kotlin.cli.pipeline.lua.LuaCliPipeline
import org.jetbrains.kotlin.codegen.forTestCompile.ForTestCompileRuntime
import org.jetbrains.kotlin.config.Services
import org.jetbrains.kotlin.config.phaser.PhaseConfig
import org.jetbrains.kotlin.config.phaser.invokeToplevel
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
        for (target in LuaTarget.entries) {
            val compiler = K2LuaCompiler()
            val arguments = compiler.createArguments().apply {
                luaTarget = target.description
                libraries = ForTestCompileRuntime.stdlibCommonForTests().absolutePath
                multiPlatform = true
                commonSources = arrayOf(common.path)
                freeArgs = listOf(common.path, leaf.path)
                verifyIr = "error"
            }
            val disposable = Disposer.newDisposable()
            try {
                val performance = compiler.defaultPerformanceManager
                val collector = GroupingMessageCollector(MessageCollector.NONE, false, false)
                val input = ArgumentsPipelineArtifact(arguments, Services.EMPTY, disposable, collector, performance)
                val output = LuaCliPipeline(performance).createCompoundPhase(arguments)
                    .invokeToplevel(PhaseConfig(), PipelineContext(performance, kaptMode = false), input) as Fir2IrPipelineArtifact
                assertEquals(target, output.configuration.luaTarget)
                val declarations = output.result.irModuleFragment.files.flatMap { it.declarations }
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
            } finally {
                Disposer.dispose(disposable)
            }
        }
    }
}
