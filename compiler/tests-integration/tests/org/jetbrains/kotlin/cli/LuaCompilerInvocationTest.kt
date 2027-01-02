/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.cli

import org.jetbrains.kotlin.build.report.BuildReporter
import org.jetbrains.kotlin.build.report.DoNothingICReporter
import org.jetbrains.kotlin.build.report.ICReporter
import org.jetbrains.kotlin.build.report.metrics.DoNothingBuildMetricsReporter
import org.jetbrains.kotlin.cli.common.ExitCode
import org.jetbrains.kotlin.cli.common.messages.MessageRenderer
import org.jetbrains.kotlin.cli.common.messages.PrintingMessageCollector
import org.jetbrains.kotlin.cli.lua.K2LuaCompiler
import org.jetbrains.kotlin.cli.pipeline.lua.LuaBackendPipelineArtifact
import org.jetbrains.kotlin.cli.pipeline.lua.LuaCliPipeline
import org.jetbrains.kotlin.cli.pipeline.lua.LuaConfigurationUpdater
import org.jetbrains.kotlin.cli.pipeline.lua.LuaIncrementalDataProvider
import org.jetbrains.kotlin.cli.pipeline.lua.LuaIncrementalResultsConsumer
import org.jetbrains.kotlin.codegen.forTestCompile.ForTestCompileRuntime
import org.jetbrains.kotlin.config.CompilerConfiguration
import org.jetbrains.kotlin.config.Services
import org.jetbrains.kotlin.config.targetPlatform
import org.jetbrains.kotlin.incremental.ChangedFiles
import org.jetbrains.kotlin.incremental.ExpectActualTrackerImpl
import org.jetbrains.kotlin.incremental.IncrementalLuaCompilerRunner
import org.jetbrains.kotlin.incremental.LookupSymbol
import org.jetbrains.kotlin.incremental.LookupTrackerImpl
import org.jetbrains.kotlin.incremental.components.ExpectActualTracker
import org.jetbrains.kotlin.incremental.components.LookupTracker
import org.jetbrains.kotlin.incremental.js.IncrementalDataProvider
import org.jetbrains.kotlin.incremental.js.IncrementalNextRoundChecker
import org.jetbrains.kotlin.incremental.js.IncrementalResultsConsumer
import org.jetbrains.kotlin.ir.backend.lua.transformers.irToLua.LuaOutput
import org.jetbrains.kotlin.ir.backend.lua.transformers.irToLua.LuaProgram
import org.jetbrains.kotlin.js.config.JsGenerationGranularity
import org.jetbrains.kotlin.library.metadata.KlibMetadataProtoBuf
import org.jetbrains.kotlin.library.metadata.parsePackageFragment
import org.jetbrains.kotlin.lua.config.LuaTarget
import org.jetbrains.kotlin.lua.config.luaIntegerWidth
import org.jetbrains.kotlin.lua.config.luaLongAsNumber
import org.jetbrains.kotlin.lua.config.luaTarget
import org.jetbrains.kotlin.lua.config.luaStrongNumberCheck
import org.jetbrains.kotlin.metadata.deserialization.NameResolverImpl
import org.jetbrains.kotlin.platform.lua.LuaPlatforms
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.TestFactory
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.PrintStream
import java.util.Properties
import java.util.concurrent.TimeUnit
import java.util.zip.ZipFile

class LuaCompilerInvocationTest {
    @Test
    fun luaOutputGranularity(@TempDir directory: File) {
        val metadata = ForTestCompileRuntime.stdlibCommonForTests()
        fun source(path: String, text: String) = directory.resolve(path).apply {
            parentFile.mkdirs()
            writeText(text.trimIndent())
        }
        val producer = source("lib/Same.kt", """
            package p
            class Value(val n: Int) { fun read() = n }
            fun answer(n: Int = 42) = Value(n)
        """)
        val library = directory.resolve("lib.klib")
        checkInvocation(
            ExitCode.OK, "", "-lua-target", "luau", "-libraries", metadata.path,
            "-output", library.path, producer.path,
        )
        val files = listOf(
            source("a/Same.kt", """
                package p
                private fun initialize(): Int {
                    println("init")
                    return answer().read()
                }
                private val value = initialize()
                fun read() = value
            """),
            source("b/Same.kt", """
                package p
                fun display() = println(read())
            """),
            source("Main.kt", """
                package q
                fun main() {
                    println("main")
                    p.display()
                    p.display()
                }
            """),
        )
        for (target in LuaTarget.entries) {
            val program = linkProgram(target, listOf(metadata, library), files)
            for (mode in JsGenerationGranularity.entries) {
                val output = program.generate(mode)
                val expected = when (mode) {
                    JsGenerationGranularity.WHOLE_PROGRAM -> listOf("main")
                    JsGenerationGranularity.PER_MODULE -> listOf("lib", "main")
                    JsGenerationGranularity.PER_FILE -> listOf("lib/p/Same.kt", "main/p/Same.kt", "main/q/Main.kt")
                }
                // Dependency modules precede main. File order within a module follows IR order.
                val names = output.map { it.name }
                assertEquals(expected.sorted(), names.sorted())
                assertEquals(expected.first(), names.first())
                val script = directory.resolve("$target-$mode.lua")
                if (mode == JsGenerationGranularity.WHOLE_PROGRAM) {
                    script.writeText(output.single().code)
                } else {
                    script.writeText(loadArtifacts(output))
                }
                checkScript(target, script, listOf("main", "init", "42", "42"))
                if (target == LuaTarget.LUA_5_3 && mode == JsGenerationGranularity.PER_MODULE) {
                    val wide = linkProgram(target, listOf(metadata, library), files, "64").generate(mode)
                    val raw = linkProgram(target, listOf(metadata, library), files, "64", true).generate(mode)
                    for (mixed in listOf(listOf(output.first(), wide.last()), listOf(wide.first(), raw.last()))) {
                        script.writeText(
                            """
                            local ok, message = pcall(function()
                            ${loadArtifacts(mixed)}
                            end)
                            assert(not ok and message:find("Incompatible Kotlin/Lua numeric ABI", 1, true))
                            print("OK")
                            """.trimIndent()
                        )
                        checkScript(target, script, listOf("OK"))
                    }
                }
            }
        }
    }

    @Test
    fun largeLinkedOutputGranularity(@TempDir directory: File) {
        val metadata = ForTestCompileRuntime.stdlibCommonForTests()
        val seats = directory.resolve("Seats.kt").apply {
            writeText(buildString {
                appendLine("package seats")
                for (seat in 1..500) appendLine("fun seat$seat() = $seat")
                for (section in 0 until 25) {
                    val values = (1..20).joinToString(" + ") { "seat${section * 20 + it}()" }
                    appendLine("private fun section$section() = $values")
                }
                val sections = (0 until 25).joinToString(" + ") { "section$it()" }
                appendLine("fun total() = $sections")
            })
        }
        val lookup = directory.resolve("Lookup.kt").apply {
            writeText("""
                package seats
                private fun initialize(): () -> Int {
                    println("init")
                    return ::seat500
                }
                val lastSeat = initialize()
            """.trimIndent())
        }
        val library = directory.resolve("inventory.klib")
        checkInvocation(
            ExitCode.OK, "", "-lua-target", "luau", "-Xverify-ir=error", "-libraries", listOf(metadata, stdlibForTarget(LuaTarget.LUAU)).joinToString(File.pathSeparator),
            "-output", library.path, seats.path, lookup.path,
        )
        val main = directory.resolve("Main.kt").apply {
            writeText("""
                package app
                import seats.*
                fun main() {
                    println(total())
                    println(lastSeat())
                    println(lastSeat == ::seat500)
                    println(lastSeat == ::seat499)
                }
            """.trimIndent())
        }
        for (target in LuaTarget.entries) {
            val runtime = stdlibForTarget(target)
            val program = linkProgram(target, listOf(metadata, library, runtime), listOf(main))
            val whole = program.generate(JsGenerationGranularity.WHOLE_PROGRAM).single()
            val wholeScript = directory.resolve("$target-whole.lua").apply { writeText(whole.code) }
            checkScript(target, wholeScript, listOf("125250", "init", "500", "true", "false"))
            for (mode in listOf(JsGenerationGranularity.PER_MODULE, JsGenerationGranularity.PER_FILE)) {
                val output = program.generate(mode)
                val expected = if (mode == JsGenerationGranularity.PER_MODULE) {
                    listOf("inventory", "main")
                } else {
                    listOf("inventory/seats/Seats.kt", "inventory/seats/Lookup.kt", "main/app/Main.kt")
                }
                // Runtime file layout can change independently of the producer and consumer.
                val names = output.map { it.name }.filterNot { it.substringBefore('/') == runtime.nameWithoutExtension }
                assertEquals(expected.sorted(), names.sorted())
                assertEquals(expected.last(), output.last().name)
                val script = directory.resolve("$target-$mode.lua")
                script.writeText(loadArtifacts(output))
                checkScript(target, script, listOf("125250", "init", "500", "true", "false"))
            }
        }
    }

    @Test
    fun deadRuntimeDeclarationsAcrossArtifacts(@TempDir directory: File) {
        val main = directory.resolve("Main.kt").apply {
            writeText("""
                interface Message { fun text(): String }
                class Greeting : Message { override fun text() = "OK" }
                fun show(message: Message) = println(message.text())
                fun main() = show(Greeting())
            """.trimIndent())
        }
        for (target in LuaTarget.entries) {
            val libraries = listOf(ForTestCompileRuntime.stdlibCommonForTests(), stdlibForTarget(target))
            val original = linkProgram(target, libraries, listOf(main))
            val optimized = linkProgram(target, libraries, listOf(main), dce = true)
            for (mode in JsGenerationGranularity.entries) {
                val output = optimized.generate(mode)
                assertTrue(output.sumOf { it.code.length } < original.generate(mode).sumOf { it.code.length })
                val script = directory.resolve("$target-$mode.lua")
                script.writeText(if (mode == JsGenerationGranularity.WHOLE_PROGRAM) output.single().code else loadArtifacts(output))
                checkScript(target, script, listOf("OK"))
            }
        }
    }

    private fun linkProgram(
        target: LuaTarget,
        dependencies: List<File>,
        files: List<File>,
        integerWidth: String? = null,
        longAsNumber: Boolean = false,
        dce: Boolean = false,
    ): LuaProgram {
        val compiler = K2LuaCompiler()
        val arguments = compiler.createArguments().apply {
            luaTarget = target.description
            luaIntegerWidth = integerWidth
            luaLongAsNumber = longAsNumber
            irDce = dce
            libraries = dependencies.joinToString(File.pathSeparator)
            freeArgs = files.map { it.path }
        }
        val pipeline = LuaCliPipeline(compiler.defaultPerformanceManager, generateInMemory = true)
        val messages = PrintingMessageCollector(System.err, MessageRenderer.PLAIN_FULL_PATHS, false)
        val output = pipeline.executeAndReturnPipeLineArtifact(arguments, Services.EMPTY, messages)
        assertEquals(ExitCode.OK, output.exitCode)
        val stats = compiler.defaultPerformanceManager.unitStats
        assertNotNull(stats.irLinkingStats)
        assertNotNull(stats.irLoweringStats)
        return (output as LuaBackendPipelineArtifact).program
    }

    private fun loadArtifacts(output: List<LuaOutput>): String {
        // Simulate a loader with separate lexical scopes on both dialects.
        return buildString {
            appendLine("local chunk = {}")
            for (artifact in output) {
                appendLine("do")
                appendLine("    local function loadArtifact()")
                appendLine(artifact.code)
                appendLine("    end")
                if (artifact === output.last()) appendLine("    return loadArtifact()(chunk)")
                else appendLine("    loadArtifact()(chunk)")
                appendLine("end")
            }
        }
    }

    @TestFactory
    fun boxTests(@TempDir directory: File): List<DynamicTest> {
        val root = File("compiler/tests-integration/testData/lua/box")
        val cases = root.walkTopDown().filter { it.extension == "kt" }.sorted().toList()
        check(cases.isNotEmpty()) { "No Lua box tests in $root" }
        val runner = directory.resolve("Main.kt").apply { writeText("fun main() = println(box())") }
        val metadata = ForTestCompileRuntime.stdlibCommonForTests()
        val runtimeSuites = setOf("exceptions", "checks", "arrays", "varargs", "long", "objects", "coroutines", "stdlib")
        return cases.flatMap { source ->
            val name = source.relativeTo(root).invariantSeparatorsPath
            val expected = source.useLines { lines -> lines.firstOrNull { it.startsWith("// EXPECTED: ") } }
                ?.removePrefix("// EXPECTED: ") ?: "OK"
            val modes = when (name.substringBefore('/')) {
                "arrays" -> listOf(true)
                "stdlib" -> listOf(false, true)
                else -> listOf(false)
            }
            LuaTarget.entries.flatMap { target ->
                modes.map { checked ->
                    val mode = if (checked) "-checked" else ""
                    DynamicTest.dynamicTest("$name [${target.description}$mode]") {
                        val script = directory.resolve("$name.$target$mode.lua")
                        val libraries = if (name.substringBefore('/') in runtimeSuites) listOf(metadata, stdlibForTarget(target)) else listOf(metadata)
                        script.parentFile.mkdirs()
                        checkInvocation(
                            ExitCode.OK, "",
                            "-lua-target", target.description, "-libraries", libraries.joinToString(File.pathSeparator),
                            *if (checked) arrayOf("-Xlua-enable-array-range-checks") else emptyArray(),
                            "-Xverify-ir=error", "-output", script.path, source.path, runner.path,
                        )
                        assertTrue(script.isFile)
                        checkScript(target, script, listOf(expected))
                    }
                }
            }
        }
    }

    @Test
    fun deadCodeElimination(@TempDir directory: File) {
        val metadata = ForTestCompileRuntime.stdlibCommonForTests()
        val declarations = directory.resolve("Values.kt").apply {
            writeText("""
                private fun initialize(): Int {
                    println("init")
                    return 40
                }
                private val value = initialize()
                private fun add(n: Int) = value + n
                fun answer() = add(2)
                private fun unused() = "unused function"
                class Unused { fun read() = "unused class" }
                val ignored get() = "unused property"
            """.trimIndent())
        }
        val main = directory.resolve("Main.kt").apply {
            writeText("""
                fun main() {
                    println("main")
                    println(answer())
                    println(answer())
                }
            """.trimIndent())
        }
        for (target in LuaTarget.entries) {
            fun compile(vararg options: String): String {
                val script = directory.resolve("$target.lua")
                checkInvocation(
                    ExitCode.OK, "", "-lua-target", target.description, "-libraries", metadata.path, "-Xverify-ir=error",
                    *options, "-output", script.path, declarations.path, main.path,
                )
                checkScript(target, script, listOf("main", "init", "42", "42"))
                return script.readText()
            }
            val original = compile()
            val optimized = compile("-Xir-dce")
            for (marker in listOf("unused function", "unused class", "unused property")) {
                assertTrue(marker in original, marker)
                assertFalse(marker in optimized, marker)
            }
        }
    }

    @Test
    fun deadCodeEliminationKeepsExports(@TempDir directory: File) {
        val source = directory.resolve("Api.kt").apply {
            writeText("""
                import kotlin.lua.LuaExport
                private fun offset() = 2
                @LuaExport fun answer(n: Int = 40) = n + offset()
                fun ordinary() = "unexported function"
            """.trimIndent())
        }
        for (target in LuaTarget.entries) {
            val libraries = listOf(ForTestCompileRuntime.stdlibCommonForTests(), stdlibForTarget(target))
            val script = directory.resolve("$target.lua")
            checkInvocation(
                ExitCode.OK, "", "-lua-target", target.description, "-libraries", libraries.joinToString(File.pathSeparator),
                "-Xir-dce", "-Xverify-ir=error", "-output", script.path, source.path,
            )
            val code = script.readText()
            assertFalse("unexported function" in code)
            val runner = directory.resolve("consumer.lua")
            runner.writeText("""
                local function load()
                $code
                end
                local api = load()
                assert(api.ordinary == nil)
                print(api.answer())
                print(api.answer(7))
            """.trimIndent())
            checkScript(target, runner, listOf("42", "9"))
        }
    }

    @Test
    fun lazyFileInitialization(@TempDir directory: File) {
        for (target in LuaTarget.entries) {
            val libraries = listOf(ForTestCompileRuntime.stdlibCommonForTests(), stdlibForTarget(target))
            val script = directory.resolve("files.$target.lua")
            checkInvocation(
                ExitCode.OK, "", "-lua-target", target.description, "-libraries", libraries.joinToString(File.pathSeparator),
                "-Xverify-ir=error", "-output", script.path, "compiler/tests-integration/testData/lua/fileInitialization",
            )
            checkScript(target, script, listOf("OK"))
        }
    }

    @Test
    fun exportAnnotations(@TempDir directory: File) {
        val metadata = ForTestCompileRuntime.stdlibCommonForTests()
        fun libraries(target: LuaTarget) = listOf(metadata, stdlibForTarget(target)).joinToString(File.pathSeparator)
        val source = directory.resolve("Api.kt")
        val library = directory.resolve("api.klib")
        fun compile(code: String, error: String? = null) {
            source.writeText("import kotlin.lua.*\n$code")
            checkInvocation(
                if (error == null) ExitCode.OK else ExitCode.COMPILATION_ERROR, error.orEmpty(),
                "-lua-target", "luau", "-libraries", libraries(LuaTarget.LUAU), "-output", library.path, source.path,
            )
        }
        val diagnostic = "@LuaExport requires a public, non-external top-level declaration"
        compile("@LuaExport private fun hidden() = 1", diagnostic)
        compile("class C { @LuaExport fun member() = 1 }", diagnostic)
        compile("@LuaExport external fun native(): Int", diagnostic)
        compile("@LuaExport inline fun <reified T> token() = T::class", "inline")
        compile("@LuaExport inline val computed get() = 7", "inline property accessors")
        compile("@LuaExport @LuaName(\"answer\") fun value() = 42\n@LuaExport val count = 1")
        ZipFile(library).use { archive ->
            val part = archive.entries().asSequence().single { it.name.endsWith(".knm") }
            val fragment = parsePackageFragment(archive.getInputStream(part).use { it.readBytes() })
            val names = NameResolverImpl(fragment.strings, fragment.qualifiedNames)
            val function = fragment.`package`.functionList.single()
            val annotations = function.annotationList.ifEmpty { function.getExtension(KlibMetadataProtoBuf.functionAnnotation) }
                .associateBy { names.getQualifiedClassName(it.id) }
            assertTrue("kotlin/lua/LuaExport" in annotations)
            val argument = annotations.getValue("kotlin/lua/LuaName").argumentList.single()
            assertEquals("answer", names.getString(argument.value.stringValue))
        }
        source.writeText("fun main() = println(value() + count)")
        val script = directory.resolve("app.lua")
        checkInvocation(
            ExitCode.OK, "", "-lua-target", "5.1", "-libraries", libraries(LuaTarget.LUA_5_1) + File.pathSeparator + library.path,
            "-output", script.path, source.path,
        )
        checkScript(LuaTarget.LUA_5_1, script, listOf("43"))

        source.writeText("@kotlin.lua.LuaExport fun total() = value() + count")
        checkInvocation(
            ExitCode.OK, "", "-lua-target", "5.1", "-libraries", libraries(LuaTarget.LUA_5_1) + File.pathSeparator + library.path,
            "-output", script.path, source.path,
        )
        val runner = directory.resolve("consumer.lua")
        runner.writeText("""
            local function load()
            ${script.readText()}
            end
            local api = load()
            assert(api.answer == nil and api.count == nil)
            print(api.total())
        """.trimIndent())
        checkScript(LuaTarget.LUA_5_1, runner, listOf("43"))
    }

    @Test
    fun exportKeyConflict(@TempDir directory: File) {
        val libraries = listOf(ForTestCompileRuntime.stdlibCommonForTests(), stdlibForTarget(LuaTarget.LUAU))
        val left = directory.resolve("Left.kt").apply {
            writeText("package left\nimport kotlin.lua.*\n@LuaExport @LuaName(\"area\") fun measure() = 1")
        }
        val right = directory.resolve("Right.kt").apply {
            writeText("package right\nimport kotlin.lua.*\n@LuaExport fun area() = 2")
        }
        val script = directory.resolve("geometry.lua")
        checkInvocation(
            ExitCode.COMPILATION_ERROR, "duplicate Lua export 'area' for 'left.measure' and 'right.area'",
            "-lua-target", "luau", "-libraries", libraries.joinToString(File.pathSeparator),
            "-output", script.path, left.path, right.path,
        )
        assertTrue(!script.exists())
    }

    @Test
    fun exportLibrary(@TempDir directory: File) {
        val source = directory.resolve("Geometry.kt").apply {
            writeText("""
                package geometry
                import kotlin.lua.*
                private fun initialize(): Int { println("init"); return 2 }
                private val factor = initialize()
                @LuaExport fun area(w: Int, h: Int) = w * h
                @LuaExport @LuaName("outer-length") fun perimeter(w: Int, h: Int) = factor * (w + h)
                @LuaName("area") fun hidden() = 0
                fun ordinary() = 0
            """.trimIndent())
        }
        for (target in LuaTarget.entries) {
            val libraries = listOf(ForTestCompileRuntime.stdlibCommonForTests(), stdlibForTarget(target))
            val program = linkProgram(target, libraries, listOf(source))
            for (mode in JsGenerationGranularity.entries) {
                val artifacts = program.generate(mode)
                val code = if (mode == JsGenerationGranularity.WHOLE_PROGRAM) artifacts.single().code else loadArtifacts(artifacts)
                val runner = directory.resolve("$target-$mode.lua")
                runner.writeText("""
                    local function load()
                    $code
                    end
                    local api = load()
                    local area = api.area
                    assert(api.ordinary == nil and api.hidden == nil and api.perimeter == nil)
                    print("loaded")
                    print(area(3, 4))
                    print(api["outer-length"](3, 4))
                """.trimIndent())
                checkScript(target, runner, listOf("loaded", "init", "12", "14"))
            }
        }
    }

    @Test
    fun exportCalls(@TempDir directory: File) {
        checkLuaLibrary(directory, """
            private var calls = 0
            @LuaExport fun score(base: Int, bonus: Int? = ++calls, n: Int = base + (bonus ?: 0)) = n
            @LuaExport fun Int.plusOffset(offset: Int) = this + offset
            @LuaExport fun relay(callback: dynamic, value: Int = 7): dynamic = callback(value)
            @LuaExport fun consume(value: Int = 0) { calls = value }
        """, """
            assert(api.score(10) == 11)
            assert(api.score(10, nil) == 10)
            assert(api.score(10, 4, 20) == 20)
            assert(api.score(10) == 12)
            assert(api.plusOffset(4, 6) == 10)
            local function results(value) return value, nil, false, nil end
            assert(select("#", api.relay(results)) == 4)
            local a, b, c = api.relay(results)
            assert(a == 7 and b == nil and c == false)
            assert(select("#", api.consume()) == 0)
            assert(api.score(0) == 1)
        """)
    }

    @Test
    fun exportOverloads(@TempDir directory: File) {
        checkLuaLibrary(directory, """
            private var calls = 0
            @LuaExport @LuaOverloads
            fun score(base: Int = 10, points: Int?, bonus: Int = 5) = base + (points ?: 0) + bonus
            @LuaExport @LuaOverloads
            fun Int.mix(a: Int = ++calls, b: Int, c: Int = a + b, d: Int) = this + a + b + c + d
            @LuaExport fun values() = intArrayOf(4, 5)
            @LuaExport @LuaOverloads
            fun sum(base: Int = 10, vararg parts: Int) = base + parts[0] + parts[1]
        """, """
            assert(api.score(2, 3, 4) == 9)
            assert(api.score(2, 3) == 10)
            assert(api.score(3) == 18)
            assert(api.score(nil) == 15)
            assert(api.mix(100, 5, 6, 7, 8) == 126)
            assert(api.mix(100, 5, 6, 8) == 130)
            assert(api.mix(100, 6, 8) == 122)
            assert(api.mix(100, 6, 8) == 124)
            assert(api.sum(api.values()) == 19)
            assert(api.sum(1, api.values()) == 10)
        """)
    }

    @Test
    fun exportDefaultFunction(@TempDir directory: File) {
        checkLuaLibrary(directory, """
            @LuaExport.Default @LuaOverloads
            fun relay(value: Int = 7, callback: dynamic): dynamic = callback(value)
        """, """
            assert(type(api) == "function")
            local function results(n) return n, nil, false end
            local n, blank, flag = api(results)
            assert(n == 7 and blank == nil and flag == false)
            assert(select("#", api(8, results)) == 3)
        """)
    }

    @Test
    fun exportDefaultSelection(@TempDir directory: File) {
        fun libraries(target: LuaTarget) = listOf(ForTestCompileRuntime.stdlibCommonForTests(), stdlibForTarget(target))
        val first = directory.resolve("First.kt").apply {
            writeText("package a\n@kotlin.lua.LuaExport.Default fun answer() = 42")
        }
        val second = directory.resolve("Second.kt")
        for (annotation in listOf("LuaExport", "LuaExport.Default")) {
            second.writeText("package b\n@kotlin.lua.$annotation fun other() = 1")
            checkInvocation(
                ExitCode.COMPILATION_ERROR, "direct Lua export 'a.answer' conflicts with 'b.other'",
                "-lua-target", "luau", "-libraries", libraries(LuaTarget.LUAU).joinToString(File.pathSeparator),
                "-output", directory.resolve("out.lua").path, first.path, second.path,
            )
        }
        for (target in LuaTarget.entries) {
            val program = linkProgram(target, libraries(target), listOf(first))
            for (mode in listOf(JsGenerationGranularity.PER_FILE, JsGenerationGranularity.PER_MODULE)) {
                val runner = directory.resolve("direct.lua")
                runner.writeText("local function load()\n" + loadArtifacts(program.generate(mode)) + "end\nprint(load()())")
                checkScript(target, runner, listOf("42"))
            }
        }
    }

    @Test
    fun exportFile(@TempDir directory: File) {
        checkLuaLibrary(directory, """
            private fun start() = 3
            internal fun internalValue() = 1
            var count = start()
            @LuaName("next") fun advance() = ++count
            @LuaExport.Ignore @LuaName("next") fun hidden() = 0
            @LuaExport.Ignore val secret = 99
            @LuaExport.Ignore inline fun <reified T> type() = T::class
            external fun nativeOnly(): Int
        """, """
            assert(api.count == 3 and api.next() == 4 and api.count == 4)
            assert(api.advance == nil and api.hidden == nil and api.secret == nil)
            assert(api.start == nil and api.internalValue == nil and api.nativeOnly == nil)
            for key in pairs(api) do assert(key == "next") end
        """, fileAnnotations = "@file:kotlin.lua.LuaExport")
    }

    @Test
    fun exportFileDiagnostics(@TempDir directory: File) {
        val source = directory.resolve("Api.kt")
        val libraries = listOf(ForTestCompileRuntime.stdlibCommonForTests(), stdlibForTarget(LuaTarget.LUAU))
        fun reject(code: String, error: String) {
            source.writeText("@file:kotlin.lua.LuaExport\nimport kotlin.lua.*\n$code")
            checkInvocation(
                ExitCode.COMPILATION_ERROR, error, "-lua-target", "luau", "-libraries", libraries.joinToString(File.pathSeparator),
                "-output", directory.resolve("api.klib").path, source.path,
            )
        }
        reject("inline fun <reified T> type() = T::class", "inline or suspend")
        reject("@LuaExport.Ignore @LuaExport fun foo() = 1", "cannot combine")
        reject("@LuaExport.Ignore @LuaExport.Default fun foo() = 1", "cannot combine")
    }

    @Test
    fun exportClassEligibility(@TempDir directory: File) {
        val source = directory.resolve("Api.kt")
        val libraries = listOf(ForTestCompileRuntime.stdlibCommonForTests(), stdlibForTarget(LuaTarget.LUAU))
        val output = directory.resolve("api.klib")
        fun compile(code: String, error: String? = null) {
            source.writeText("import kotlin.lua.*\n$code")
            checkInvocation(
                if (error == null) ExitCode.OK else ExitCode.COMPILATION_ERROR, error.orEmpty(),
                "-lua-target", "luau", "-libraries", libraries.joinToString(File.pathSeparator),
                "-output", output.path, source.path,
            )
        }
        val diagnostic = "@LuaExport requires a public, non-external top-level declaration"
        compile("@LuaExport internal class Hidden", diagnostic)
        compile("class Outer { @LuaExport class Nested }", diagnostic)
        compile("@LuaExport external interface Native", diagnostic)
        compile("@LuaExport enum class Color { RED }")
        compile("@LuaExport @LuaName(\"Ticket\") class Pass(val id: Int)")
        ZipFile(output).use { archive ->
            val part = archive.entries().asSequence().single { it.name.endsWith(".knm") }
            val fragment = parsePackageFragment(archive.getInputStream(part).use { it.readBytes() })
            val names = NameResolverImpl(fragment.strings, fragment.qualifiedNames)
            val klass = fragment.class_List.single()
            val annotations = klass.annotationList.ifEmpty { klass.getExtension(KlibMetadataProtoBuf.classAnnotation) }
                .associateBy { names.getQualifiedClassName(it.id) }
            assertTrue("kotlin/lua/LuaExport" in annotations)
            assertEquals("Ticket", names.getString(annotations.getValue("kotlin/lua/LuaName").argumentList.single().value.stringValue))
        }
    }

    @Test
    fun exportClassTables(@TempDir directory: File) {
        checkLuaLibrary(directory, """
            @LuaExport @LuaName("Ticket") class Pass(val id: Int, val copies: Int = id + 1)
            @LuaExport fun copies(value: Pass) = value.copies
            @LuaExport class Hidden private constructor()
            @LuaExport class Factory @LuaExport.Ignore constructor()
            @LuaExport fun create() = Factory()
        """, """
            local p = api.Ticket(5)
            assert(rawequal(getmetatable(p), api.Ticket))
            assert(api.copies(p) == 6 and api.copies(api.Ticket(2, 9)) == 9)
            assert(not pcall(setmetatable, p, {}))
            assert(api.Pass == nil and not pcall(api.Hidden))
            assert(not pcall(api.Factory) and getmetatable(api.create()) == api.Factory)
        """)
    }

    @Test
    fun exportDirectClass(@TempDir directory: File) {
        checkLuaLibrary(directory, """
            @LuaExport.Default class Ticket
        """, """
            local a, b = api(), api()
            assert(rawequal(getmetatable(a), api))
            assert(a ~= b and a:equals(a))
        """)
    }

    @Test
    fun exportMethods(@TempDir directory: File) {
        checkLuaLibrary(directory, """
            @LuaExport interface Left { @LuaName("first") fun read(): Int }
            @LuaExport interface Right { @LuaName("second") fun read(): Int }
            @LuaExport open class Base : Left, Right {
                override fun read() = 1
                @LuaExport.Ignore fun hidden() = 2
                @LuaName("read-more") fun more(n: Int = read()) = n + 1
            }
            @LuaExport class Child : Base() {
                override fun read() = super.read() + 10
            }
            @LuaExport fun throughLeft(value: Left) = value.read()
        """, """
            local c = api.Child()
            assert(c:first() == 11 and c:second() == 11 and api.throughLeft(c) == 11)
            assert(rawequal(c.first, c.second))
            assert(c["read-more"](c) == 12 and c["read-more"](c, 5) == 6)
            assert(c.read == nil and c.hidden == nil and c.more == nil)
            assert(api.Base():first() == 1)
        """)
    }

    @Test
    fun exportMemberConflicts(@TempDir directory: File) {
        val libraries = listOf(ForTestCompileRuntime.stdlibCommonForTests(), stdlibForTarget(LuaTarget.LUAU))
        val source = directory.resolve("Api.kt")
        fun reject(code: String, error: String) {
            source.writeText("import kotlin.lua.*\n$code")
            checkInvocation(
                ExitCode.COMPILATION_ERROR, error, "-lua-target", "luau", "-libraries", libraries.joinToString(File.pathSeparator),
                "-output", directory.resolve("api.lua").path, source.path,
            )
        }
        reject("@LuaExport class A { fun f() = 1; fun f(i: Int) = i }", "duplicate Lua member 'f'")
        reject("@LuaExport class A { val x get() = 1; val getX = 2 }", "duplicate Lua member 'getX'")
        reject("""@LuaExport class A { @LuaName("create") constructor(i: Int); companion object { @LuaStatic fun create() = 1 } }""", "duplicate Lua class member")
        reject("""@LuaExport class A { operator fun plus(x: Int) = x; @LuaName("add") operator fun plus(a: A) = 0 }""", "ambiguous Lua operator")
        reject("@LuaExport class A(val __index: Int)", "reserved Lua member '__index'")
        reject("@LuaExport class A { @LuaName(\"__eq\") fun same() = true }", "reserved Lua member '__eq'")
        reject("@LuaExport class A { fun equals(i: Int) = i }", "reserved Lua member 'equals'")
        reject("""
            @LuaExport interface I { fun read(): Int }
            @LuaExport class A : I { @LuaName("fetch") override fun read() = 2 }
        """, "cannot rename")
    }

    @Test
    fun exportInstanceProperties(@TempDir directory: File) {
        checkLuaLibrary(directory, """
            @LuaExport interface Item {
                @get:LuaName("read") @set:LuaName("write") var amount: Int?
            }
            @LuaExport open class Stock(@LuaName("quantity") var amount: Int?)
            @LuaExport class Batch : Stock(1), Item
            @LuaExport class Counter : Item {
                override var amount: Int? = 2
                val doubled get() = (amount ?: 0) * 2
                var limited = 0
                    set(value) { field = value + 1 }
                @LuaExport.Ignore val hidden = 0
            }
            @LuaExport class Other(val quantity: Int)
            @LuaExport fun readStock(stock: Stock) = stock.amount
        """, """
            local b = api.Batch()
            assert(b.quantity == 1 and b:read() == 1)
            b:write(nil)
            assert(rawget(b, "quantity") == nil and b.quantity == nil)
            b.quantity = 5
            assert(api.readStock(b) == 5 and b:read() == 5)
            local c = api.Counter()
            assert(c.amount == nil and c:read() == 2 and c.hidden == nil)
            c:write(3)
            assert(c:getDoubled() == 6 and c.getAmount == nil)
            c:setLimited(9)
            assert(c:getLimited() == 10 and c.limited == nil)
            assert(api.Other(7).quantity == 7)
        """)
    }

    @Test
    fun exportSingletons(@TempDir directory: File) {
        checkLuaLibrary(directory, """
            private var starts = 0
            @LuaExport fun initialized() = starts
            @LuaExport object Log {
                var count = ++starts
                fun next() = ++count
            }
            @LuaExport class Ticket {
                companion object Factory {
                    val started = ++starts
                    fun create() = Ticket()
                }
            }
            @LuaExport class Hidden private constructor() {
                companion object { val started = ++starts }
            }
            @LuaExport fun log() = Log
            @LuaExport fun factory() = Ticket.Factory
        """, """
            local ticket = api.Ticket
            assert(rawget(ticket, "Factory") == nil)
            assert(ticket.missing == nil and api.initialized() == 0)
            local log = api.Log
            assert(rawequal(log, api.log()) and log:next() == 2)
            assert(api.Log.count == 2 and api.initialized() == 1)
            local instance = ticket()
            assert(api.initialized() == 2 and instance.Factory == nil)
            local factory = ticket.Factory
            assert(rawequal(rawget(ticket, "Factory"), factory) and getmetatable(ticket).__index == nil)
            assert(rawequal(factory, api.factory()) and factory.started == 2)
            assert(rawequal(getmetatable(factory:create()), ticket))
            assert(api.Hidden.Companion.started == 3 and not pcall(api.Hidden))
            assert(rawget(api.Hidden, "Companion").started == 3 and getmetatable(api.Hidden) == nil)
            assert(api.initialized() == 3)
        """)
    }

    @Test
    fun exportDirectObject(@TempDir directory: File) {
        checkLuaLibrary(directory, """
            @LuaExport.Default object Counter {
                var count = 0
                fun next() = ++count
                fun self() = Counter
            }
        """, """
            assert(rawequal(api, api:self()))
            assert(api:next() == 1 and api.count == 1)
        """)
    }

    @Test
    fun exportStaticFunctions(@TempDir directory: File) {
        checkLuaLibrary(directory, """
            private var starts = 0
            @LuaExport fun initialized() = starts
            @LuaExport class Factory(val id: Int) {
                fun label() = id
                companion object Creator : (Int) -> Int {
                    init { ++starts }
                    @LuaStatic override fun invoke(n: Int) = n + 1
                    @LuaStatic fun label() = 0
                    @LuaStatic @LuaName("run") fun relay(callback: dynamic, n: Int? = 7): dynamic = callback(n)
                }
            }
            @LuaExport class Hidden private constructor() {
                companion object : (Int) -> Int {
                    @LuaStatic override fun invoke(n: Int) = n + 2
                }
            }
            @LuaExport fun callable(x: Any) = x is Function1<*, *>
        """, """
            local F, H = api.Factory, api.Hidden
            local invoke = F.invoke
            assert(api.initialized() == 0)
            assert(invoke(4) == 5 and api.initialized() == 1)
            assert(rawequal(rawget(F, "Creator"), F.Creator))
            assert(F.Creator(4) == 5 and F.Creator:invoke(4) == 5)
            assert(F(4).id == 4 and F(4):label() == 4 and F.label() == 0)
            assert(not api.callable(F(4)) and api.callable(F.Creator))
            assert(H.invoke(4) == 6 and not pcall(H, 4) and not api.callable(H))
            local function echo(n) return n, nil, false end
            assert(F.relay == nil and F.run(echo) == 7 and F.run(echo, nil) == nil)
            assert(select("#", F.run(echo)) == 3 and F.Creator:run(echo) == 7)
            assert(api.initialized() == 1)
        """)
    }

    @Test
    fun exportStaticConflict(@TempDir directory: File) {
        val source = directory.resolve("Api.kt").apply {
            writeText("""
                import kotlin.lua.*
                @LuaExport class Ticket {
                    companion object Factory { @LuaStatic fun Factory() = 1 }
                }
            """.trimIndent())
        }
        val libraries = listOf(ForTestCompileRuntime.stdlibCommonForTests(), stdlibForTarget(LuaTarget.LUAU))
        checkInvocation(
            ExitCode.COMPILATION_ERROR, "duplicate Lua class member 'Factory'", "-lua-target", "luau",
            "-libraries", libraries.joinToString(File.pathSeparator), "-output", directory.resolve("api.lua").path, source.path,
        )
    }

    @Test
    fun exportStaticProperties(@TempDir directory: File) {
        checkLuaLibrary(directory, """
            @LuaExport interface Settings {
                @get:LuaName("read") @set:LuaName("write") var option: Int
            }
            private var starts = 0
            @LuaExport fun initialized() = starts
            @LuaExport class Game {
                companion object : Settings {
                    @LuaStatic var difficulty: Int? = ++starts
                    @LuaStatic val isHard get() = (difficulty ?: 0) >= 3
                    @LuaStatic override var option = 0
                    @LuaStatic var version = 1
                        private set
                    @LuaStatic var isReady = false
                    @LuaStatic var score = 1
                        set(value) { field = value * 2 }
                }
            }
        """, """
            local G = api.Game
            local set = G.setDifficulty
            assert(api.initialized() == 0)
            set(5)
            assert(rawequal(rawget(G, "Companion"), G.Companion))
            assert(api.initialized() == 1 and G.Companion.difficulty == 5 and G.difficulty == nil)
            assert(G.isHard() and G.Companion:isHard() and G.setHard == nil)
            G.Companion.difficulty = nil
            assert(G.getDifficulty() == nil and not G.isHard())
            G.write(7)
            assert(G.Companion:read() == 7 and G.read() == 7 and G.getOption == nil)
            assert(G.getVersion() == 1 and G.setVersion == nil)
            G.setReady(true)
            assert(G.isReady() and G.Companion.isReady)
            G.setScore(4)
            assert(G.getScore() == 8 and G.Companion:getScore() == 8)
        """)
    }

    @Test
    fun exportStaticPropertyDiagnostics(@TempDir directory: File) {
        val source = directory.resolve("Api.kt")
        val libraries = listOf(ForTestCompileRuntime.stdlibCommonForTests(), stdlibForTarget(LuaTarget.LUA_5_1))
        fun reject(code: String, diagnostic: String) {
            source.writeText("import kotlin.lua.*\n$code")
            checkInvocation(
                ExitCode.COMPILATION_ERROR, diagnostic, "-lua-target", "5.1", "-libraries", libraries.joinToString(File.pathSeparator),
                "-output", directory.resolve("api.lua").path, source.path,
            )
        }
        reject("class C { @LuaStatic val x = 0 }", "@LuaStatic requires")
        reject("@LuaExport class C { companion object { @LuaStatic val x = 1; @LuaStatic fun getX() = 2 } }",
               "duplicate Lua class member 'getX'")
    }

    @Test
    fun exportFailedCompanion(@TempDir directory: File) {
        checkLuaLibrary(directory, """
            private var starts = 0
            private var callback: dynamic = null
            @LuaExport fun initialized() = starts
            @LuaExport fun failureName(error: Throwable) = error::class.simpleName!!.toUtf8()
            @LuaExport class Broken {
                companion object {
                    init {
                        ++starts
                        callback()
                    }
                    @LuaStatic fun read() = starts
                }
            }
        """, """
            local B = api.Broken
            local ok, err = pcall(B.read)
            assert(not ok and rawget(B, "Companion") == nil)
            local again, second = pcall(function() return B.Companion end)
            assert(api.failureName(err) == "ExceptionInInitializerError")
            assert(not again and api.failureName(second) == "NoClassDefFoundError")
            assert(not pcall(B) and api.initialized() == 1 and rawget(B, "Companion") == nil)
        """)
    }

    @Test
    fun exportSecondaryConstructors(@TempDir directory: File) {
        checkLuaLibrary(directory, """
            @LuaExport class Ticket private constructor(val id: Int) {
                var count = 1
                @LuaName("issue") constructor(id: Int, extra: Int = 2) : this(id) { count += extra }
                @LuaName("blank") constructor() : this(0, 0)
                @LuaExport.Ignore @LuaName("hidden") constructor(flag: Boolean) : this(1)
                companion object { val ready = true }
            }
            @LuaExport class Public(val id: Int) {
                @LuaName("empty") constructor() : this(0)
            }
        """, """
            local T = api.Ticket
            assert(not pcall(T, 2) and T.hidden == nil)
            local t = T.issue(7)
            assert(rawequal(getmetatable(t), T) and t.id == 7 and t.count == 3)
            assert(rawget(T, "Companion").ready and T.issue(2, 4).count == 5)
            assert(T.blank().count == 1 and not pcall(T))
            assert(api.Public(5).id == 5 and api.Public.empty().id == 0)
        """)
    }

    @Test
    fun exportArithmeticOperators(@TempDir directory: File) {
        checkLuaLibrary(directory, """
            private var calls = 0
            @LuaExport fun count() = calls
            @LuaExport open class Score(val n: Int) {
                @LuaName("add") open operator fun plus(other: Score) = n + other.n
                @LuaExport.Ignore operator fun plus(i: Int) = n + i
                operator fun minus(other: dynamic): Int { ++calls; return n }
                operator fun times(i: Int) = n * i
                operator fun div(i: Int) = n / i
                operator fun rem(i: Int) = n % i
                operator fun unaryMinus() = -n
                operator fun get(i: Int) = n + i
                operator fun invoke() = n
            }
            @LuaExport class Child : Score(4) {
                override fun plus(other: Score) = other.n + 10
            }
        """, """
            local a, b = api.Score(-7), api.Child()
            assert(a + b == -3 and a:add(b) == -3 and a.plus == nil)
            assert(b + a == 3 and b:add(a) == 3)
            assert(not pcall(function() return 3 - a end) and api.count() == 0)
            assert(a - false == -7 and api.count() == 1)
            assert(a * 3 == -21 and a / 3 == -2 and a % 3 == -1 and -a == 7)
            assert(a[3] == nil and a:get(3) == -4 and not pcall(a) and a:invoke() == -7)
        """)
    }

    @Test
    fun exportOrdering(@TempDir directory: File) {
        checkLuaLibrary(directory, """
            @LuaExport open class Rank(val n: Int) {
                @LuaName("compare") open operator fun compareTo(other: Rank) = n - other.n
            }
            @LuaExport class Last : Rank(0) {
                override fun compareTo(other: Rank) = 1
            }
            @LuaExport class Mixed {
                operator fun compareTo(other: Int) = other
            }
        """, """
            local a, b, c = api.Rank(2), api.Rank(3), api.Last()
            assert(a < b and b > a and a <= a and b >= a and not (b < a))
            assert(c:compare(a) == 1 and not (c < a) and not (c <= a))
            assert(a:compare(c) == 2 and not (a < c) and not (a <= c))
            local mixed = api.Mixed()
            assert(mixed:compareTo(1) == 1 and not pcall(function() return mixed < mixed end))
        """)
    }

    @Test
    fun exportEnumEntries(@TempDir directory: File) {
        checkLuaLibrary(directory, """
            private var starts = 0
            @LuaExport fun initialized() = starts
            @LuaExport enum class Priority(val level: Int) {
                LOW(1), HIGH(2) { override fun score() = 10 };
                init { ++starts }
                open fun score() = level
                companion object {
                    @LuaStatic fun highest() = HIGH
                }
            }
            @LuaExport fun low() = Priority.values()[0]
            @LuaExport fun high() = Priority.valueOf("HIGH")
        """, """
            local P = api.Priority
            assert(P.missing == nil and rawget(P, "LOW") == nil and api.initialized() == 0)
            local high = P.HIGH
            assert(api.initialized() == 2 and not pcall(P))
            assert(rawequal(high, api.high()) and rawequal(rawget(P, "LOW"), api.low()))
            assert(P.LOW:score() == 1 and high:score() == 10 and high.level == 2)
            assert(P.LOW < high and high >= P.LOW and not (high < P.LOW))
            assert(tostring(P.LOW) == "LOW" and not rawequal(P.LOW, high))
            assert(rawequal(P.highest(), high) and rawequal(P.Companion:highest(), high))
        """)
    }

    @Test
    fun exportDirectEnum(@TempDir directory: File) {
        checkLuaLibrary(directory, """
            @LuaExport.Default enum class Status {
                READY;
                companion object {
                    @LuaStatic fun first() = READY
                }
            }
        """, """
            assert(rawequal(api.first(), rawget(api, "READY")) and api.READY ~= nil)
            assert(rawequal(api.Companion:first(), api.READY) and getmetatable(api) == nil)
        """)
    }

    @Test
    fun exportFailedEnum(@TempDir directory: File) {
        checkLuaLibrary(directory, """
            private var callback: dynamic = null
            private var starts = 0
            @LuaExport fun initialized() = starts
            @LuaExport enum class Broken {
                FIRST, SECOND;
                init {
                    if (++starts == 2) callback()
                }
            }
        """, """
            local B = api.Broken
            assert(not pcall(function() return B.FIRST end))
            assert(not pcall(function() return B.SECOND end))
            assert(api.initialized() == 2 and rawget(B, "FIRST") == nil and rawget(B, "SECOND") == nil)
        """)
    }

    @Test
    fun exportNativeArithmetic(@TempDir directory: File) {
        checkLuaLibrary(directory, """
            external interface Scalar {
                operator fun plus(n: Double): Double
                operator fun minus(n: Double): Double
                operator fun times(n: Double): Double
                operator fun div(n: Double): Double
                operator fun rem(n: Double): Double
                operator fun unaryMinus(): Double
            }
            @LuaExport fun add(x: Scalar) = x + 3.0
            @LuaExport fun subtract(x: Scalar) = x - 3.0
            @LuaExport fun multiply(x: Scalar) = x * 3.0
            @LuaExport fun divide(x: Scalar) = x / 2.0
            @LuaExport fun modulo(x: Scalar) = x % 3.0
            @LuaExport fun negate(x: Scalar) = -x
        """, """
            assert(api.add(5) == 8 and api.subtract(5) == 2 and api.multiply(5) == 15)
            assert(api.divide(5) == 2.5 and api.modulo(-7) == 2 and api.negate(5) == -5)
        """)
    }

    @Test
    fun exportNativeOperatorResolution(@TempDir directory: File) {
        checkLuaLibrary(directory, """
            external interface Vector {
                operator fun plus(other: Vector): Vector
                operator fun plus(scale: Double): Vector
                fun plus(label: LuaString): LuaString
            }
            @LuaExport fun sum(a: Vector, b: Vector) = a + b
            @LuaExport fun explicit(a: Vector, b: Vector) = a.plus(b)
            @LuaExport fun scale(a: Vector) = a.plus(4.0)
            @LuaExport fun label(a: Vector) = a.plus("name".toUtf8())
            @LuaExport fun discard(left: () -> Vector, right: () -> Vector) {
                left() + right()
            }
        """, """
            local log = ""
            local mt = {
                __metatable = false,
                __add = function(a, b)
                    log = log .. "+"
                    return a.n + (type(b) == "table" and b.n or b)
                end
            }
            local a = setmetatable({n = 2, plus = function(self, name) return name .. self.n end}, mt)
            local b = setmetatable({n = 3}, mt)
            assert(api.sum(a, b) == 5 and api.explicit(a, b) == 5 and api.scale(a) == 6)
            assert(api.label(a) == "name2" and log == "+++")
            log = ""
            api.discard(function() log = log .. "L"; return a end, function() log = log .. "R"; return b end)
            assert(log == "LR+")
        """)
    }

    @Test
    fun exportNativeOperatorReferences(@TempDir directory: File) {
        checkLuaLibrary(directory, """
            external interface Vector {
                operator fun plus(n: Double): Double
                operator fun invoke(n: Double): Double
            }
            external interface tonumber {
                companion object {
                    operator fun invoke(text: LuaString): Double
                }
            }
            @LuaExport fun bound(next: () -> Vector): Double {
                val plus = next()::plus
                return plus(1.0) + plus(2.0)
            }
            @LuaExport fun unbound(v: Vector) = (Vector::plus)(v, 3.0)
            @LuaExport fun call(v: Vector) = (v::invoke)(4.0)
            @LuaExport fun factory(): Double {
                val parse = tonumber.Companion::invoke
                return tonumber("1".toUtf8()) + tonumber.invoke("2".toUtf8()) + parse("3".toUtf8())
            }
        """, """
            local calls = 0
            local v = setmetatable({n = 5}, {
                __add = function(self, x) return self.n + x end,
                __call = function(self, x) return self.n * x end,
                __index = function() error("unexpected method lookup") end
            })
            assert(api.bound(function() calls = calls + 1; return v end) == 13 and calls == 1)
            assert(api.unbound(v) == 8 and api.call(v) == 20)
            assert(api.factory() == 6)
        """)
    }

    @Test
    fun exportExternalNames(@TempDir directory: File) {
        checkLuaLibrary(directory, """
            @LuaName("tonumber") external fun parse(s: LuaString): Double
            @LuaName("math") external object Numbers {
                @LuaName("abs") @LuaStatic fun absolute(x: Double): Double
            }
            @LuaName("tonumber") external interface Parser {
                companion object { operator fun invoke(s: LuaString): Double }
            }
            external interface Record {
                @LuaName("a.b") var amount: Double
                @LuaName("end") fun finish(): Double
            }
            @LuaExport fun run(r: Record): Double {
                r.amount = Numbers.absolute(parse("-3".toUtf8())) + Parser("2".toUtf8())
                return (r::finish)() + r.amount
            }
        """, """
            local r = {["end"] = function(self) return self["a.b"] end}
            assert(api.run(r) == 10 and r["a.b"] == 5 and r.amount == nil)
        """)
    }

    @Test
    fun exportNativeImportAnnotations(@TempDir directory: File) {
        val libraries = listOf(ForTestCompileRuntime.stdlibCommonForTests(), stdlibForTarget(LuaTarget.LUAU))
        val source = directory.resolve("Bindings.kt")
        val library = directory.resolve("bindings.klib")
        fun compile(code: String, error: String? = null) {
            source.writeText(code.trimIndent())
            checkInvocation(
                if (error == null) ExitCode.OK else ExitCode.COMPILATION_ERROR, error.orEmpty(),
                "-lua-target", "luau", "-libraries", libraries.joinToString(File.pathSeparator),
                "-output", library.path, source.path,
            )
        }
        compile("""@kotlin.lua.LuaModule("x") fun local() = 1""", "top-level external")
        compile("""external interface X { @kotlin.lua.LuaModule("x") fun member() }""", "top-level external")
        compile("""@kotlin.lua.LuaModule("x") external var value: Int""", "mutable")
        compile("""
            @file:kotlin.lua.LuaQualifier("a..b")
            external fun area(): Int
        """, "empty segment")
        compile("""
            @file:kotlin.lua.LuaModule("geometry")
            @kotlin.lua.LuaModule("x") external fun area(): Int
        """, "file-level")
        compile("""
            @kotlin.lua.LuaModule("./a.b/path") @kotlin.lua.LuaQualifier("a.b") external fun area(): Int
        """)
        ZipFile(library).use { archive ->
            val part = archive.entries().asSequence().single { it.name.endsWith(".knm") }
            val fragment = parsePackageFragment(archive.getInputStream(part).use { it.readBytes() })
            val names = NameResolverImpl(fragment.strings, fragment.qualifiedNames)
            val function = fragment.`package`.functionList.single()
            val annotations = function.annotationList.ifEmpty { function.getExtension(KlibMetadataProtoBuf.functionAnnotation) }
                .associate { names.getQualifiedClassName(it.id) to names.getString(it.argumentList.single().value.stringValue) }
            assertEquals("./a.b/path", annotations["kotlin/lua/LuaModule"])
            assertEquals("a.b", annotations["kotlin/lua/LuaQualifier"])
        }
    }

    @Test
    fun exportFileModule(@TempDir directory: File) {
        checkLuaLibrary(directory, """
            @LuaName("area") external fun rectangle(x: Int, y: Int): Int
            external var unit: Int
            @LuaExport fun measure(): Int {
                unit = 3
                return rectangle(4, 5) + unit
            }
        """, """
            assert(api.measure() == 23 and api.measure() == 23)
        """, """
            @file:kotlin.lua.LuaModule("geometry")
            @file:kotlin.lua.LuaQualifier("shapes.rectangle")
            package bindings.geometry
        """, """
            local loaded = false
            local function require(name)
                assert(name == "geometry" and not loaded)
                loaded = true
                return {shapes = {rectangle = {area = function(x, y) return x * y end}}}
            end
        """)
    }

    @Test
    fun exportDirectModules(@TempDir directory: File) {
        checkLuaLibrary(directory, """
            @LuaModule("./a.b/square") external fun square(n: Int): Int
            @LuaModule("tools") @LuaQualifier("math") external object Numbers {
                @LuaStatic fun abs(n: Int): Int
                fun offset(n: Int): Int
            }
            @LuaModule("a\"b\\c") external val answer: Int
            @LuaQualifier("math") @LuaName("abs") external fun magnitude(x: Int): Int
            @LuaExport fun run() = square(3) + Numbers.abs(-2) + Numbers.offset(1) + answer + magnitude(-3)
        """, """
            assert(api.run() == 62)
        """, loader = """
            local function require(name)
                if name == "./a.b/square" then return function(n) return n * n end end
                if name == "tools" then
                    return {math = {base = 5, abs = math.abs, offset = function(self, n) return self.base + n end}}
                end
                assert(name == 'a"b\\c')
                return 42
            end
        """)
    }

    @Test
    fun exportModuleCompanion(@TempDir directory: File) {
        checkLuaLibrary(directory, """
            @LuaModule("vector") @LuaQualifier("api.Vector")
            external interface Vector {
                val x: Int
                companion object {
                    @LuaStatic fun new(x: Int, y: Int): Vector
                    fun fromPair(x: Int, y: Int): Vector
                    operator fun invoke(x: Int, y: Int): Vector
                }
            }
            @LuaExport fun reference() = Vector
            @LuaExport fun companion() = Vector.Companion
            @LuaExport fun run(next: () -> Int): Int {
                val detached = Vector::fromPair
                val a = Vector.new(next(), next())
                val b = detached(next(), next())
                val c = Vector(next(), next())
                val d = Vector.invoke(next(), next())
                return a.x + b.x + c.x + d.x
            }
        """, """
            assert(rawequal(api.reference(), api.companion()))
            local i = 0
            assert(api.run(function() i = i + 1; return i end) == 16 and i == 8)
        """, loader = """
            local function require(name)
                assert(name == "vector")
                local V = {}
                function V.new(...)
                    local x, y = ...
                    assert(select("#", ...) == 2 and y == x + 1)
                    return {x = x}
                end
                function V.fromPair(self, ...)
                    assert(rawequal(self, V))
                    return V.new(...)
                end
                setmetatable(V, {__call = V.fromPair, __index = function() error("unexpected lookup") end})
                return {api = {Vector = V}}
            end
        """)
    }

    @Test
    fun exportTypeOnlyModule(@TempDir directory: File) {
        checkLuaLibrary(directory, """
            @LuaModule("absent") external interface Item {
                val id: Int
                companion object { fun make(): Item }
            }
            @LuaExport fun read(item: Item) = item.id
        """, """
            assert(api.read({id = 42}) == 42)
        """, loader = """
            local function require(name) error("type-only import: " .. name) end
        """)
    }

    @Test
    fun exportNonCallableModule(@TempDir directory: File) {
        checkLuaLibrary(directory, """
            @LuaModule("factory") external interface Factory {
                companion object { operator fun invoke(): Int }
            }
            @LuaExport fun run() = Factory()
        """, """
            assert(not pcall(api.run))
        """, loader = """
            local function require(name) return {new = function() return 42 end} end
        """)
    }

    @Test
    fun exportValueClassSemantics(@TempDir directory: File) {
        checkLuaLibrary(directory, """
            private var starts = 0
            interface Length { fun size(): Int }
            value class Meter(val n: Int) : Length {
                init { ++starts }
                override fun size() = n
                fun twice() = Meter(n * 2)
            }
            value class Second(val n: Int)
            value class Maybe(val n: Int?)
            fun <T> identity(x: T): T = x
            @LuaExport fun test(): Boolean {
                val m = Meter(3)
                val x: Any = identity(m)
                val l: Length = m
                val a: Maybe? = Maybe(null)
                val missing: Maybe? = null
                return x != Second(3) && x != 3 && x is Meter && x == Meter(3) &&
                    x.hashCode() == 3 && x.toString() == "Meter(n=3)" &&
                    l.size() == 3 && m.twice().n == 6 && starts == 3 &&
                    a != missing && a?.n == null
            }
        """, """
            assert(api.test())
        """)
    }

    @Test
    fun exportValueClass(@TempDir directory: File) {
        checkLuaLibrary(directory, """
            @LuaExport value class Distance(val meters: Int) {
                fun doubled() = Distance(meters * 2)
            }
            @LuaExport fun erased(x: Any) = x is Distance
            @LuaExport fun read(next: () -> Int): Int {
                val d = Distance(next())
                return d.meters + d.meters + Distance(1).meters
            }
        """, """
            local D = api.Distance
            local d = D(4)
            assert(d == D(4) and d:doubled().meters == 8)
            assert(api.erased(d) and not api.erased(4))
            local calls = 0
            local mt = getmetatable(D)
            local construct = mt.__call
            mt.__call = function(...) error("unexpected value class allocation") end
            assert(api.read(function() calls = calls + 1; return 4 end) == 9 and calls == 1)
            mt.__call = construct
        """)
    }

    @Test
    fun exportNativeLuaString(@TempDir directory: File) {
        checkLuaLibrary(directory, """
            fun <T> identity(x: T) = x
            @LuaExport fun isBytes(x: Any?) = x is LuaString
            @LuaExport fun bytesOrNull(x: Any?) = identity(x) as? LuaString
            @LuaExport fun bytes(x: Any?) = x as LuaString
            @LuaExport fun pass(x: LuaString): Any = identity(x)
            @LuaExport fun decode(bytes: LuaString) = bytes.decodeUtf8()
            @LuaExport fun encode(text: String) = text.toUtf8()
            private class Label(val text: String) {
                override fun toString() = text
            }
            @LuaExport fun label(text: String): Any = Label(text)
            @LuaExport fun isolated(prefix: String) = prefix + "\uDC00\uD800"
            @LuaExport fun render(value: Any): Int = value.toString()[4].code
            @LuaExport fun interpolate(value: Any?): Int = "[${'$'}value]"[6].code
            @LuaExport fun renderedLength(value: Any): Int = try {
                value.toString().length
            } catch (e: IllegalArgumentException) {
                -1
            }
            @LuaExport fun decodedLength(bytes: LuaString): Int = try {
                bytes.decodeUtf8().length
            } catch (e: IllegalArgumentException) {
                -1
            }
        """, """
            local binary = string.char(255, 0, 128, 65, 0)
            for _, value in ipairs({"", "hello", binary}) do
                assert(api.isBytes(value))
                assert(api.bytesOrNull(value) == value and api.bytes(value) == value)
                assert(rawequal(api.pass(value), value))
            end
            local high = string.char(0xED, 0xA0, 0x80)
            local low = string.char(0xED, 0xB0, 0x80)
            local pair = string.char(0xF0, 0x90, 0x80, 0x80)
            local replacement = string.char(0xEF, 0xBF, 0xBD)
            local before = string.char(0xED, 0x9F, 0xBF) .. pair .. string.char(0)
            local text = api.isolated(api.decode(before))
            local label = api.label(text)
            for i = 1, 2 do
                assert(tostring(text) == before .. replacement .. replacement)
                assert(tostring(label) == tostring(text))
                assert(api.render(label) == 0xDC00 and api.interpolate(label) == 0xD800)
                assert(api.encode(text) == tostring(text))
            end
            local mixed = string.char(0, 0xC2, 0x80, 0xE0, 0xA0, 0x80, 0xF4, 0x8F, 0xBF, 0xBF)
            for _, bytes in ipairs({"", "hello", before, pair, mixed}) do
                local text = api.decode(bytes)
                assert(not api.isBytes(text) and api.encode(text) == bytes)
            end
            assert(api.decodedLength(mixed) == 5 and api.decodedLength(pair) == 2)
            for _, bytes in ipairs({
                binary, high, low, high .. low, string.char(0x80), string.char(0xC0, 0x80),
                string.char(0xE0, 0x9F, 0xBF), string.char(0xF0, 0x8F, 0xBF, 0xBF),
                string.char(0xC2), string.char(0xE2, 0x82), string.char(0xF0, 0x90, 0x80),
                string.char(0xE2, 0x41, 0xAC), string.char(0xF4, 0x90, 0x80, 0x80),
            }) do
                assert(api.isBytes(bytes) and api.pass(bytes) == bytes)
                assert(api.decodedLength(bytes) == -1)
            end
            local fake = setmetatable({}, {__tostring = function() return binary end})
            assert(api.renderedLength(fake) == -1 and api.renderedLength(binary) == -1)
            assert(not api.isBytes(fake) and not api.isBytes(nil) and not api.isBytes(123))
            assert(api.bytesOrNull(fake) == nil and not pcall(api.bytes, fake))
            assert(api.LuaString == nil)
        """)
    }

    @Test
    fun exportCharCodeUnits(@TempDir directory: File) {
        checkLuaLibrary(directory, """
            @LuaExport fun wrapped(value: Int) = value.toChar().code
            @LuaExport fun checked(value: Int): Int =
                try { Char(value).code } catch (_: IllegalArgumentException) { -1 }
            @LuaExport fun shift(value: Int, delta: Int) = (value.toChar() + delta).code
            @LuaExport fun back(value: Int, delta: Int) = (value.toChar() - delta).code
            @LuaExport fun distance(value: Int) = value.toChar() - '\u0000'
            @LuaExport fun less(value: Int) = value.toChar() < '\uD800'
            @LuaExport fun compare(value: Int) = value.toChar().compareTo('\uD800')
            @LuaExport fun last(value: Int) = value.toChar() == '\uFFFF'
            @LuaExport fun hash(value: Int) = value.toChar().hashCode()
        """, """
            for _, code in ipairs({0, 65, 0xD800, 0xDC00, 0xFFFF}) do
                assert(api.checked(code) == code and api.wrapped(code) == code)
                assert(api.hash(code) == code and api.distance(code) == code)
                assert(api.last(code) == (code == 0xFFFF))
            end
            assert(api.checked(-1) == -1 and api.checked(65536) == -1)
            assert(api.wrapped(-1) == 65535 and api.wrapped(65536) == 0)
            assert(api.shift(65535, 2) == 1 and api.back(0, 1) == 65535)
            assert(api.less(0xD7FF) and not api.less(0xD800))
            assert(api.compare(0xD7FF) < 0 and api.compare(0xD800) == 0 and api.compare(0xD801) > 0)
        """)
    }

    @Test
    fun exportErasedChar(@TempDir directory: File) {
        checkLuaLibrary(directory, """
            fun <T> identity(value: T) = value
            @LuaExport fun box(code: Int): Any = identity(code.toChar())
            @LuaExport fun generic(code: Int) = identity(code.toChar()).code
            @LuaExport fun isUnit(value: Any?) = value is Char
            @LuaExport fun isNumber(value: Any?) = value is Int
            @LuaExport fun nullable(value: Any?) = value is Char?
            @LuaExport fun code(value: Any?) = (value as Char).code
            fun read(value: Char?) = value?.code
            @LuaExport fun widen(value: Char) = read(value as Char?)
            @LuaExport fun narrow(value: Char?) = (value as Char).code
            @Suppress("USELESS_CAST")
            @LuaExport fun safeNarrow(value: Char?) = read(value as? Char)
            @LuaExport fun toDynamic(value: Char): dynamic = value
            @LuaExport fun nullableDynamic(value: Char?): dynamic = value
            @LuaExport fun forward(callback: dynamic, value: Char) = callback(value)
            @LuaExport fun trusted(value: dynamic) = read(value)
            @LuaExport fun checked(value: dynamic) = read(value as Char?)
            @LuaExport fun safeDynamic(value: dynamic) = read(value as? Char)
            @LuaExport fun safeCode(value: Any?) = (value as? Char)?.code
            @LuaExport fun same(left: Any?, right: Any?) = left == right
            @LuaExport fun equalTo(code: Int, value: Any?) = code.toChar().equals(value)
            @LuaExport fun nullableEquals(left: Any?, right: Any?) = (left as Char?) == (right as Char?)
            @LuaExport fun hash(value: Any) = value.hashCode()
            @LuaExport fun text(value: Any) = value.toString()
            @LuaExport fun typedText(code: Int) = code.toChar().toString()
            @LuaExport fun sum(code: Int): Int {
                var sum = 0
                for (c in arrayOf(code.toChar(), 'A')) sum += c.code
                return sum
            }
        """, """
            for _, code in ipairs({0, 65, 0xD800, 0xFFFF}) do
                local ch = api.box(code)
                assert(api.widen(code) == code and api.narrow(code) == code and api.safeNarrow(code) == code)
                assert(api.toDynamic(code) == code and api.nullableDynamic(code) == code)
                assert(api.forward(type, code) == "number")
                assert(api.trusted(code) == code and api.safeDynamic(code) == nil and not pcall(api.checked, code))
                assert(api.checked(ch) == code and api.safeDynamic(ch) == code)
                assert(api.isUnit(ch) and not api.isNumber(ch) and not api.isUnit(code))
                assert(api.generic(code) == code and api.code(ch) == code and api.safeCode(ch) == code)
                assert(api.safeCode(code) == nil and not pcall(api.code, code))
                assert(api.hash(ch) == code and api.same(ch, api.box(code)))
                assert(not api.same(ch, code) and not api.same(code, ch))
                assert(api.equalTo(code, ch) and not api.equalTo(code, code))
                assert(api.nullable(ch) and api.nullableEquals(ch, api.box(code)))
                assert(not api.nullableEquals(ch, nil) and not api.nullableEquals(nil, ch))
            end
            assert(not pcall(api.narrow, nil) and api.safeNarrow(nil) == nil)
            assert(api.nullableDynamic(nil) == nil)
            assert(api.trusted(nil) == nil and api.checked(nil) == nil and api.safeDynamic(nil) == nil)
            assert(not api.same(api.box(65), api.box(66)))
            assert(api.nullable(nil) and not api.isUnit(nil) and api.safeCode(nil) == nil)
            assert(api.nullableEquals(nil, nil) and not api.equalTo(0, nil))
            local erased, typed = api.text(api.box(65)), api.typedText(65)
            assert(type(erased) == "table" and type(typed) == "table")
            assert(tostring(erased) == "A" and tostring(typed) == "A")
            assert(tostring(api.typedText(0xD800)) == string.char(239, 191, 189) and api.sum(3) == 68)
        """)
    }

    @Test
    fun exportCharSequence(@TempDir directory: File) {
        checkLuaLibrary(directory, """
            class Units(val first: Int, override val length: Int) : CharSequence {
                override fun get(index: Int): Char {
                    if (index < 0 || index >= length) throw IndexOutOfBoundsException()
                    return (first + index).toChar()
                }
                override fun subSequence(startIndex: Int, endIndex: Int): CharSequence =
                    Units(first + startIndex, endIndex - startIndex)
            }

            @LuaExport fun joinText(left: String, right: String) = "${'$'}left${'$'}right"
            @LuaExport fun isText(value: Any?) = value is String
            @LuaExport fun isNative(value: Any?) = value is LuaString
            @LuaExport fun hashText(value: Any) = value.hashCode()
            @LuaExport fun orderText(left: String, right: String) = left.compareTo(right)
            @LuaExport fun asText(value: Any) = value.toString()
            @LuaExport fun mixed() = "\u0000😀😀"
            @LuaExport fun literal() = "\u0000λ€😀\uD800!\uDC00"
            @LuaExport fun sequence(custom: Boolean): Any = if (custom) Units(0xD7FF, 3) else "Lua"
            @LuaExport fun isSequence(value: Any?) = value is CharSequence
            @LuaExport fun size(value: Any) = (value as CharSequence).length
            @LuaExport fun unit(value: CharSequence, index: Int) = value[index].code
            @LuaExport fun slice(value: CharSequence, start: Int, end: Int) = value.subSequence(start, end)
            @LuaExport fun stringLength(value: String) = value.length
            @LuaExport fun stringUnit(value: String, index: Int) = value[index].code
            @LuaExport fun stringSlice(value: String, start: Int, end: Int) = value.subSequence(start, end)
        """, """
            local mixed = api.mixed()
            local high, low = api.stringSlice(mixed, 1, 2), api.stringSlice(mixed, 2, 3)
            local pair = string.char(240, 159, 152, 128)
            local joined = api.joinText(high, low)
            assert(tostring(joined) == pair and api.hashText(joined) == 1772899)
            assert(rawequal(joined, api.asText(joined)))
            assert(api.orderText(high, joined) < 0 and api.orderText(joined, high) > 0)
            assert(api.orderText(joined, api.stringSlice(mixed, 3, 5)) == 0)
            assert(tostring(api.joinText(low, high)) == tostring(low) .. tostring(high))
            assert(tostring(api.joinText(high, api.stringSlice(mixed, 0, 0))) == tostring(high))
            assert(type(mixed) == "table" and api.isText(mixed) and not api.isNative(mixed))
            assert(not api.isText(pair) and not api.isSequence(pair) and api.isNative(pair))
            local literal = api.literal()
            assert(api.size(literal) == 8 and api.unit(literal, 0) == 0)
            assert(api.unit(literal, 1) == 955 and api.unit(literal, 2) == 8364)
            assert(api.unit(literal, 3) == 0xD83D and api.unit(literal, 4) == 0xDE00)
            assert(api.unit(literal, 5) == 0xD800 and api.unit(literal, 7) == 0xDC00)
            local units, text = api.sequence(true), api.sequence(false)
            assert(api.isSequence(units) and api.isSequence(text))
            assert(not api.isSequence(nil) and not api.isSequence(123) and not api.isSequence({length=3}))
            assert(api.size(units) == 3 and api.size(text) == 3)
            assert(api.unit(units, 1) == 0xD800 and api.unit(text, 1) == 117)
            local tail, prefix = api.slice(units, 1, 3), api.slice(text, 0, 2)
            assert(api.size(tail) == 2 and api.unit(tail, 0) == 0xD800 and api.unit(tail, 1) == 0xD801)
            assert(api.size(prefix) == 2 and api.unit(prefix, 0) == 76 and api.unit(prefix, 1) == 117)
            assert(api.size(api.slice(text, 3, 3)) == 0 and api.size(api.slice(units, 1, 1)) == 0)
            local supplementary = string.char(240, 159, 152, 128)
            assert(tostring(mixed) == string.char(0) .. supplementary .. supplementary)
            assert(api.stringLength(mixed) == 5 and api.size(mixed) == 5)
            assert(api.stringUnit(mixed, 1) == 0xD83D and api.unit(mixed, 2) == 0xDE00)
            local split = api.stringSlice(mixed, 2, 4)
            assert(api.size(split) == 2 and api.unit(split, 0) == 0xDE00 and api.unit(split, 1) == 0xD83D)
            assert(tostring(api.slice(mixed, 2, 2)) == "" and tostring(api.slice(mixed, 1, 3)) == supplementary)
            assert(not pcall(api.unit, mixed, 5) and not pcall(api.slice, mixed, -1, 0))
            assert(not pcall(api.slice, mixed, 2, 1) and not pcall(api.slice, mixed, 6, 6))
        """)
    }

    @Test
    fun exportCompactStringStorage(@TempDir directory: File) {
        // Inspect internal storage through the standard friend-module mechanism.
        checkLuaLibrary(directory, """
            @LuaExport fun bytes(text: String) = text.bytes
            @LuaExport fun wide(text: String) = text.wide
            @LuaExport fun decoded(bytes: LuaString) = bytes.decodeUtf8()
            @LuaExport fun unit(text: String, index: Int) = text[index].code
            @LuaExport fun ascii() = "A\u0000\u007F"
            @LuaExport fun units() = "\u0080\u0100😀\uD800"
            @LuaExport fun join(a: String, b: String) = a + b
            @LuaExport fun slice(s: String, a: Int, b: Int) = s.subSequence(a, b) as String
            @LuaExport fun same(a: String, b: String) = a == b && a.hashCode() == b.hashCode()
            @LuaExport fun zero() = "\u0000"
            @LuaExport fun zeros() = "\u0000\u0001"
        """, """
            local a, w = api.ascii(), api.units()
            local narrow = string.char(65, 0, 127)
            local expanded = string.char(65, 0, 0, 0, 127, 0)
            local units = string.char(128, 0, 0, 1, 61, 216, 0, 222, 0, 216)
            assert(not api.wide(a) and api.bytes(a) == narrow)
            assert(api.wide(w) and api.bytes(w) == units)
            assert(api.same(a, api.decoded(narrow)) and not api.wide(api.decoded(narrow)))
            assert(api.wide(api.decoded(string.char(194, 128))))
            assert(api.unit(w, 0) == 128 and api.unit(w, 4) == 0xD800)
            assert(not pcall(api.unit, w, -1) and not pcall(api.unit, w, 5))
            assert(api.bytes(api.join(a, a)) == narrow .. narrow)
            assert(api.bytes(api.join(w, a)) == units .. expanded)
            assert(api.bytes(api.join(w, w)) == units .. units)
            local both = api.join(a, w)
            assert(api.bytes(both) == expanded .. units)
            local prefix = api.slice(both, 0, 3)
            assert(not api.wide(prefix) and api.same(a, prefix))
            assert(not api.wide(api.slice(w, 1, 1)))
            local single = api.slice(w, 1, 2)
            assert(api.bytes(single) == api.bytes(api.zeros()) and not api.same(single, api.zeros()))
            assert(api.same(api.slice(prefix, 1, 2), api.zero()))
        """, friendStdlib = true)
    }

    @Test
    fun exportLuauNativeTypes(@TempDir directory: File) {
        checkLuaLibrary(directory, """
            class LuauVector
            fun <T> identity(x: T) = x
            @LuaExport fun isVector(x: Any?) = x is kotlin.lua.LuauVector
            @LuaExport fun isBuffer(x: Any?) = x is LuauBuffer
            @LuaExport fun isLocal(x: Any?) = x is LuauVector
            @LuaExport fun localValue(): Any = LuauVector()
            @LuaExport fun vectorValue(x: Any?) = identity(x) as? kotlin.lua.LuauVector
            @LuaExport fun bufferValue(x: Any?) = identity(x) as LuauBuffer
            @LuaExport fun nullable(x: Any?) = x is LuauBuffer?
            @LuaExport fun pass(v: kotlin.lua.LuauVector) = identity(v)
        """, """
            local v, b = vector.create(1, -2, 3), buffer.create(4)
            assert(api.isVector(v) and not api.isVector(b) and not api.isVector({x=1,y=-2,z=3}))
            assert(api.isBuffer(b) and not api.isBuffer(v) and not api.isBuffer({}))
            assert(not api.isLocal(v) and api.isLocal(api.localValue()) and not api.isVector(api.localValue()))
            assert(api.nullable(nil) and api.nullable(b) and not api.nullable(v))
            assert(api.vectorValue(b) == nil and api.vectorValue(v) == v and api.pass(v).y == -2)
            local same = api.bufferValue(b)
            assert(rawequal(same, b) and not pcall(api.bufferValue, v))
            buffer.writeu8(same, 0, 42)
            assert(buffer.readu8(b, 0) == 42 and api.LuauBuffer == nil and api.LuauVector == nil)
        """, targets = listOf(LuaTarget.LUAU))
    }

    @Test
    fun exportNativeLibraryCompatibility(@TempDir directory: File) {
        val metadata = ForTestCompileRuntime.stdlibCommonForTests()
        val lua = stdlibForTarget(LuaTarget.LUA_5_1)
        val luau = stdlibForTarget(LuaTarget.LUAU)
        fun compile(name: String, target: String, text: String, dependency: File?, error: String = ""): File {
            val source = directory.resolve("$name.kt").apply { writeText(text) }
            val output = directory.resolve("$name.klib")
            checkInvocation(
                if (error.isEmpty()) ExitCode.OK else ExitCode.COMPILATION_ERROR, error,
                "-lua-target", target, "-Xrender-internal-diagnostic-names",
                "-libraries", listOfNotNull(metadata, if (target == "luau") luau else lua, dependency).joinToString(File.pathSeparator),
                "-output", output.path, source.path,
            )
            assertEquals(error.isEmpty(), output.exists())
            return output
        }

        val portable = compile("plain", "luau", "fun plain() = 1", null)
        val signature = "fun vector(x: kotlin.lua.LuauVector) = x"
        compile("fake", "luau", "class Fake : kotlin.lua.LuauBuffer", null, "Inheriting LuauBuffer")
        val api = compile("api", "luau", signature, null)
        val body = compile("body", "luau", "private fun bytes(x: Any?) = x is kotlin.lua.LuauBuffer", null)
        for (target in listOf("5.1", "5.3")) {
            compile("reuse", target, "fun reuse() = plain()", portable)
            compile("absent", target, signature, null, "UNRESOLVED_REFERENCE")
            for (library in listOf(luau, api, body)) {
                compile("reject", target, "fun plain() = 1", library, "unsupported native Lua types")
            }
        }
    }

    private fun checkLuaLibrary(
        directory: File,
        declarations: String,
        consumer: String,
        fileAnnotations: String = "",
        loader: String = "",
        targets: List<LuaTarget> = LuaTarget.entries,
        friendStdlib: Boolean = false,
    ) {
        val source = directory.resolve("Api.kt").apply { writeText("$fileAnnotations\nimport kotlin.lua.*\n" + declarations.trimIndent()) }
        for (target in targets) {
            val stdlib = stdlibForTarget(target)
            val libraries = listOf(ForTestCompileRuntime.stdlibCommonForTests(), stdlib)
            val library = directory.resolve("api.lua")
            checkInvocation(
                ExitCode.OK, "", "-lua-target", target.description, "-Xverify-ir=error",
                *if (friendStdlib) arrayOf("-Xfriend-modules=${stdlib.path}") else emptyArray(),
                "-libraries", libraries.joinToString(File.pathSeparator), "-output", library.path, source.path,
            )
            if (loader.isNotEmpty()) library.writeText(loader.trimIndent() + "\n" + library.readText())
            val runner = directory.resolve("consumer.lua")
            val module = if (target == LuaTarget.LUAU) "./api" else library.invariantSeparatorsPath
            val load = if (target == LuaTarget.LUAU) "require" else "dofile"
            runner.writeText("local api = $load(\"$module\")\n" + consumer.trimIndent() + "\nprint('OK')")
            checkScript(target, runner, listOf("OK"))
        }
    }

    @Test
    fun exportProperties(@TempDir directory: File) {
        checkLuaLibrary(directory, """
            private fun initialize() = 42
            @LuaExport @LuaName("value") var count: Int? = initialize()
            @LuaExport fun reset() { count = 10 }
            @LuaExport val doubled get() = (count ?: 0) * 2
            @LuaExport val isEmpty get() = count == null
            @LuaExport @get:LuaName("read") @set:LuaName("write")
            var adjusted: Int
                get() = count ?: 0
                set(n) { count = n + 1 }
            @LuaExport var locked = 5
                private set
        """, """
            api.value = 7
            assert(api.getDoubled() == 14)
            api.value = nil
            assert(api.isEmpty() and api.value == nil)
            api.reset()
            assert(api.value == 10)
            api.write(4)
            assert(api.read() == 5 and api.value == 5)
            assert(api.count == nil and api.setDoubled == nil)
            assert(api.locked == 5 and api.setLocked == nil)
            assert(not pcall(function() api.locked = 0 end))
        """)
    }

    @Test
    fun exportPropertyNames(@TempDir directory: File) {
        val libraries = listOf(ForTestCompileRuntime.stdlibCommonForTests(), stdlibForTarget(LuaTarget.LUA_5_1))
        val source = directory.resolve("Api.kt")
        fun reject(declarations: String, error: String) {
            source.writeText("import kotlin.lua.*\n$declarations")
            checkInvocation(
                ExitCode.COMPILATION_ERROR, error, "-lua-target", "5.1", "-libraries", libraries.joinToString(File.pathSeparator),
                "-output", directory.resolve("api.lua").path, source.path,
            )
        }
        reject("@LuaExport val size get() = 1\n@LuaExport fun getSize() = 0", "duplicate Lua export 'getSize'")
        reject("@LuaExport @LuaName(\"size\") val n get() = 1", "name the exported accessors")
        reject("@LuaExport @get:LuaName(\"read\") var n = 0\n    set(value) { field = value }", "name the exported accessors")
        reject("@LuaExport @get:LuaName(\"read\") val n = 1", "name the exported field")
    }

    // Each test owns its output directory. Lua 5.1 and 5.3 share the PUC library.
    private fun stdlibForTarget(target: LuaTarget): File = when (target) {
        LuaTarget.LUA_5_1, LuaTarget.LUA_5_3 -> ForTestCompileRuntime.distKotlincLibFile("kotlin-stdlib-lua.klib")
        LuaTarget.LUAU -> ForTestCompileRuntime.distKotlincLibFile("kotlin-stdlib-luau.klib")
    }

    private fun checkInvocation(expected: ExitCode, diagnostic: String, vararg args: String) {
        val output = ByteArrayOutputStream()
        val result = PrintStream(output).use { K2LuaCompiler().exec(it, *args) }
        assertEquals(expected, result, output.toString())
        if (diagnostic.isEmpty()) assertEquals("", output.toString())
        else assertTrue(diagnostic in output.toString(), output.toString())
    }

    @Test
    fun informationalInvocationsNeedNoDialect() {
        checkInvocation(ExitCode.OK, "-lua-target", "-help")
        checkInvocation(ExitCode.OK, "kotlinc-lua", "-version")
    }

    @Test
    fun compilationRequiresAnExplicitSupportedDialect() {
        checkInvocation(ExitCode.COMPILATION_ERROR, "no value passed for argument -lua-target", "-lua-target")
        checkInvocation(ExitCode.COMPILATION_ERROR, "missing required -lua-target", "source.kt")
        checkInvocation(ExitCode.COMPILATION_ERROR, "missing required -lua-target", "-version", "source.kt")
        for (value in listOf("5.4", "5.5", "unknown")) {
            checkInvocation(ExitCode.COMPILATION_ERROR, "unknown Lua target: $value", "-lua-target", value, "source.kt")
        }
    }

    @Test
    fun dialectReachesConfiguration() {
        val compiler = K2LuaCompiler()
        for (target in LuaTarget.entries) {
            val args = compiler.createArguments()
            compiler.parseArguments(arrayOf("-lua-target", target.description, "source.kt"), args)
            val configuration = CompilerConfiguration.create()
            LuaConfigurationUpdater.fillConfiguration(args, configuration)
            assertEquals(LuaPlatforms.defaultLuaPlatform, configuration.targetPlatform)
            assertEquals(target, configuration.luaTarget)
        }
    }

    @Test
    fun lua53NumericOptions() {
        val compiler = K2LuaCompiler()
        for (width in listOf(null, "32", "64")) {
            for (strong in listOf(false, true)) {
                val args = compiler.createArguments()
                val options = buildList {
                    addAll(listOf("-lua-target", "5.3"))
                    if (width != null) add("-Xlua-integer-width=$width")
                    if (strong) add("-Xlua-strong-number-check")
                }
                compiler.parseArguments(options.toTypedArray(), args)
                val configuration = CompilerConfiguration.create()
                LuaConfigurationUpdater.fillConfiguration(args, configuration)
                assertEquals(width?.toInt() ?: 32, configuration.luaIntegerWidth)
                assertEquals(strong, configuration.luaStrongNumberCheck)
                assertEquals(false, configuration.luaLongAsNumber)
            }
        }
        for (target in listOf("5.1", "luau")) {
            for (option in listOf("-Xlua-integer-width=32", "-Xlua-strong-number-check", "-Xlua-long-as-number")) {
                checkInvocation(ExitCode.COMPILATION_ERROR, "require Lua 5.3", "-lua-target", target, option, "source.kt")
            }
        }
        for (width in listOf(emptyArray(), arrayOf("-Xlua-integer-width=32"))) {
            checkInvocation(ExitCode.COMPILATION_ERROR, "requires '-Xlua-integer-width=64'", "-lua-target", "5.3", *width, "-Xlua-long-as-number", "source.kt")
        }
        checkInvocation(ExitCode.COMPILATION_ERROR, "integer width", "-lua-target", "5.3", "-Xlua-integer-width=16", "source.kt")
    }

    @Test
    fun lua53NumericPredicates(@TempDir directory: File) {
        val source = directory.resolve("Api.kt").apply {
            writeText("""
                import kotlin.lua.*
                @LuaExport fun small(x: Any?) = x is Byte
                @LuaExport fun integer(x: Any?) = x as? Int
                @LuaExport fun floating(x: Any?) = x is Double?
                @LuaExport fun convert(x: Int): Any = x.toDouble()
                @LuaExport fun folded(): Any = 21.0 + 21.0
                @LuaExport fun increment(x: Int): Any = x + 1
                @LuaExport fun mask(x: Int) = x and Int.MIN_VALUE
                @LuaExport fun product(x: Int, y: Int) = x * y
                @LuaExport fun once(f: dynamic) = f() is Float
            """.trimIndent())
        }
        val libraries = listOf(ForTestCompileRuntime.stdlibCommonForTests(), stdlibForTarget(LuaTarget.LUA_5_1))
        for (width in listOf(null, "32", "64")) {
            val output = directory.resolve("api.lua")
            val options = listOfNotNull(width?.let { "-Xlua-integer-width=$it" })
            checkInvocation(
                ExitCode.OK, "", "-lua-target", "5.3", "-Xlua-strong-number-check", *options.toTypedArray(),
                "-libraries", libraries.joinToString(File.pathSeparator), "-output", output.path, source.path,
            )
            assertTrue(output.readText().startsWith("-- Kotlin/Lua integer-width=${width ?: "32"} long-as-number=false strong-number-check=true"))
            val runner = directory.resolve("run.lua")
            runner.writeText("""
                local minimum = math.mininteger
                math.mininteger = -2147483647 - 1
                local ok, message = pcall(dofile, "${output.invariantSeparatorsPath}")
                math.mininteger = minimum
                assert(ok == ${width != "64"})
                if not ok then assert(string.find(message, "64-bit", 1, true)) end
                local api = dofile("${output.invariantSeparatorsPath}")
                assert(api.small(300) and not api.small(1.0))
                assert(api.integer(42) == 42 and api.integer(42.0) == nil)
                assert(api.integer(false) == nil and api.integer(nil) == nil)
                assert(api.floating(nil) and api.floating(42.0) and not api.floating(42))
                assert(api.floating(api.convert(42)) and api.floating(api.folded()))
                assert(api.integer(api.increment(2147483647)) == -2147483648)
                assert(api.mask(-1) == -2147483648 and api.product(2147483647, 2147483647) == 1)
                local calls = 0
                assert(api.once(function() calls = calls + 1 return 1.0 end) and calls == 1)
                print("OK")
            """.trimIndent())
            checkScript(LuaTarget.LUA_5_3, runner, listOf("OK"))
        }
    }

    @Test
    fun lua53LongStorageAndErasure(@TempDir directory: File) {
        val source = directory.resolve("Numbers.kt").apply {
            writeText("""
                import kotlin.lua.*

                private fun <T> identity(x: T): T = x
                private fun Long.add(delta: Long): Long = this + delta
                @LuaExport fun typed() = longArrayOf(9007199254740993L, Long.MIN_VALUE, Long.MAX_VALUE)
                @LuaExport fun erased(): Any = 9007199254740993L
                @LuaExport fun exposed(): dynamic = 9007199254740993L
                @LuaExport fun unsigned(): dynamic = ULong.MAX_VALUE
                @LuaExport fun uint(): dynamic = UInt.MAX_VALUE
                @LuaExport fun signed(x: Any?) = x is Long
                @LuaExport fun word(x: Any?) = x is ULong
                @LuaExport fun lower(x: Any?) = x is UInt
                @LuaExport fun intValue(x: Any?) = x as? Int
                @LuaExport fun longValue(x: Any?) = x as? Long
                @LuaExport fun real(x: Any?) = x is Double
                @LuaExport fun fromDynamic(x: dynamic) = (x as Long) == 9007199254740993L
                @LuaExport fun exact(): Boolean {
                    val id = 9007199254740993L
                    val a = arrayOf<Long?>(id, null, Long.MIN_VALUE, Long.MAX_VALUE)
                    val next: (Long) -> Long = { it + 1L }
                    val add: (Long) -> Long = id::add
                    val x = identity(id)
                    if (!x.equals(id) || next(x) != 9007199254740994L) return false
                    if (add(1L) != next(x)) return false
                    return a[0] == id && a[1] == null && a[2] == Long.MIN_VALUE && a[3] == Long.MAX_VALUE &&
                            x - 9007199254740992L == 1L && x * 3L == 27021597764222979L &&
                            identity(ULong.MAX_VALUE) / 3uL == 6148914691236517205uL &&
                            -7L / 3L == -2L && -7L % 3L == -1L
                }
            """.trimIndent())
        }
        val libraries = listOf(ForTestCompileRuntime.stdlibCommonForTests(), stdlibForTarget(LuaTarget.LUA_5_1))
        for ([width, unboxed] in listOf(null to false, 32 to false, 64 to false, 64 to true)) {
            for (strong in listOf(false, true)) {
                val output = directory.resolve("numbers.lua")
                val options = buildList {
                    if (width != null) add("-Xlua-integer-width=$width")
                    if (unboxed) add("-Xlua-long-as-number")
                    if (strong) add("-Xlua-strong-number-check")
                }
                checkInvocation(
                    ExitCode.OK, "", "-lua-target", "5.3", "-Xverify-ir=error", *options.toTypedArray(),
                    "-libraries", libraries.joinToString(File.pathSeparator), "-output", output.path, source.path,
                )
                val runner = directory.resolve("verify.lua")
                runner.writeText("""
                    local api = dofile("${output.invariantSeparatorsPath}")
                    local wide, unboxed, strong = ${width == 64}, $unboxed, $strong
                    local a = api.typed()
                    assert((math.type(a[1]) == "integer") == wide)
                    if wide then
                        assert(a[1] == 9007199254740993 and a[2] == math.mininteger and a[3] == math.maxinteger)
                    end
                    local c = api.erased()
                    assert((type(c) == "number") == unboxed and api.signed(c))
                    assert(api.signed(42) == unboxed and api.signed(42.0) == (unboxed and not strong))
                    assert((api.intValue(c) ~= nil) == unboxed and api.real(c) == (unboxed and not strong))
                    assert(api.signed(api.exposed()) and api.fromDynamic(api.exposed()))
                    assert(api.word(api.unsigned()) and not api.signed(api.unsigned()))
                    assert(api.lower(api.uint()) and not api.lower(4294967295))
                    assert(api.intValue(42.5) == (not strong and 42.5 or nil))
                    assert(api.longValue(42.5) == (unboxed and not strong and 42.5 or nil))
                    assert(api.longValue(nil) == nil)
                    assert(api.exact())
                    print("OK")
                """.trimIndent())
                checkScript(LuaTarget.LUA_5_3, runner, listOf("OK"))
            }
        }
    }

    @Test
    fun reportsSourceDiagnosticsBeforeCodeGeneration(@TempDir directory: File) {
        val file = directory.resolve("Seating.kt")
        val stdlib = ForTestCompileRuntime.stdlibCommonForTests().absolutePath
        for (target in LuaTarget.entries) {
            val args = arrayOf("-lua-target", target.description, "-libraries", stdlib, "-Xrender-internal-diagnostic-names", file.path)
            file.writeText("fun seatsLeft(capacity: Int, reserved: Int): Int = capacity - reserved")
            checkInvocation(ExitCode.COMPILATION_ERROR, "with -output", *args)
            file.writeText("fun seatsLeft(): Int = missing")
            checkInvocation(ExitCode.COMPILATION_ERROR, "[UNRESOLVED_REFERENCE]", *args)
            file.writeText("fun seatsLeft(): Int = true")
            checkInvocation(ExitCode.COMPILATION_ERROR, "[RETURN_TYPE_MISMATCH]", *args)
            file.writeText("fun invoke(f: (Int) -> Int) = f(1, 2)")
            checkInvocation(ExitCode.COMPILATION_ERROR, "[TOO_MANY_ARGUMENTS]", *args)
        }
        assertEquals(listOf(file), directory.listFiles()?.toList())
    }

    @Test
    fun lowersGuardedSeatingFunction(@TempDir directory: File) {
        val source = directory.resolve("Seating.kt").apply {
            writeText("""
                package example.seating

                typealias SeatCount = Int

                fun seatsLeft(capacity: SeatCount, reserved: SeatCount): SeatCount {
                    require(capacity >= 0 && reserved in 0..capacity)
                    return capacity - reserved
                }
            """.trimIndent())
        }
        for (target in LuaTarget.entries) {
            checkInvocation(
                ExitCode.COMPILATION_ERROR, "with -output",
                "-lua-target", target.description, "-libraries", ForTestCompileRuntime.stdlibCommonForTests().absolutePath,
                "-Xverify-ir=error", source.path,
            )
        }
        assertEquals(listOf(source), directory.listFiles()?.toList())
    }

    @Test
    fun analyzesCommonAndLuaSources(@TempDir directory: File) {
        val common = directory.resolve("Common.kt").apply {
            writeText("fun seatsLeft(capacity: Int, reserved: Int): Int = capacity - reserved")
        }
        val leaf = directory.resolve("Seating.kt").apply { writeText("fun remaining() = seatsLeft(12, 5)") }
        for (target in LuaTarget.entries) {
            checkInvocation(
                ExitCode.COMPILATION_ERROR, "with -output",
                "-lua-target", target.description, "-libraries", ForTestCompileRuntime.stdlibCommonForTests().absolutePath,
                "-Xmulti-platform", "-Xcommon-sources=${common.path}", common.path, leaf.path,
            )
        }
    }

    @Test
    fun qualifiedNamesAreAvailableOnlyInCommonSources(@TempDir directory: File) {
        val common = directory.resolve("Common.kt").apply { writeText("fun name() = String::class.qualifiedName") }
        val leaf = directory.resolve("Platform.kt")
        for (target in LuaTarget.entries) {
            val libraries = listOf(ForTestCompileRuntime.stdlibCommonForTests(), stdlibForTarget(target))
            val output = directory.resolve("$target.lua")
            val args = arrayOf(
                "-lua-target", target.description, "-libraries", libraries.joinToString(File.pathSeparator),
                "-Xmulti-platform", "-Xrender-internal-diagnostic-names", "-Xfragments=commonMain,gameMain",
                "-Xfragment-refines=gameMain:commonMain", "-Xfragment-sources=commonMain:$common,gameMain:$leaf",
                common.path, leaf.path,
            )
            leaf.writeText("""fun main() { check(name() == null); println("OK") }""")
            checkInvocation(ExitCode.OK, "", "-output", output.path, *args)
            checkScript(target, output, listOf("OK"))
            leaf.writeText("fun platformName() = String::class.qualifiedName")
            checkInvocation(ExitCode.COMPILATION_ERROR, "UNSUPPORTED_REFLECTION_API", *args)
        }
    }

    @Test
    fun incrementalLuaCompilerRunner(@TempDir directory: File) {
        for (target in LuaTarget.entries) {
            val root = directory.resolve(target.name).apply { mkdirs() }
            val cache = root.resolve("cache")
            val output = root.resolve("out/main.klib")
            val neighbor = output.resolveSibling("unrelated.txt").apply { parentFile.mkdirs(); writeText("keep") }
            val paths = listOf(ForTestCompileRuntime.stdlibCommonForTests(), stdlibForTarget(target)).joinToString(File.pathSeparator)
            val library = root.resolve("Library.kt").apply { writeText("fun number() = 10") }
            val main = root.resolve("Main.kt").apply { writeText("fun main() = println(number())") }
            val extra = root.resolve("Extra.kt").apply {
                writeText(if (target == LuaTarget.LUAU) "private fun test(x: Any?) = x is kotlin.lua.LuauBuffer" else "class Extra")
            }

            fun build(expected: String, vararg compiled: File) {
                val sources = listOf(library, main, extra).filter { it.exists() }
                val actual = mutableSetOf<File>()
                val reporter = object : ICReporter by DoNothingICReporter {
                    override fun reportCompileIteration(incremental: Boolean, sourceFiles: Collection<File>, exitCode: ExitCode) {
                        actual.addAll(sourceFiles)
                    }
                }
                val runner = IncrementalLuaCompilerRunner(
                    cache, BuildReporter(reporter, DoNothingBuildMetricsReporter), cache.resolve("history.bin")
                )
                val args = K2LuaCompiler().createArguments().apply {
                    luaTarget = target.description
                    libraries = paths
                    outputFile = output.path
                    incrementalCompilation = true
                }
                val messages = PrintingMessageCollector(System.err, MessageRenderer.PLAIN_FULL_PATHS, false)
                assertEquals(ExitCode.OK, runner.compile(sources, args, messages, ChangedFiles.DeterminableFiles.ToBeComputed))
                assertEquals(compiled.toSet(), actual)
                assertEquals("keep", neighbor.readText())
                ZipFile(output).use { archive ->
                    val manifest = Properties()
                    archive.getInputStream(archive.getEntry("default/manifest")).use { manifest.load(it) }
                    val requirement = if (target == LuaTarget.LUAU && extra.exists()) "buffer" else null
                    assertEquals(requirement, manifest.getProperty("lua_required_native_types"))
                }
                val script = root.resolve("main.lua")
                checkInvocation(ExitCode.OK, "", "-lua-target", target.description, "-libraries", paths, "-Xinclude=$output", "-output", script.path)
                checkScript(target, script, listOf(expected))
            }

            build("10", library, main, extra)
            assertTrue(output.delete())
            build("10", library, main, extra)
            library.writeText("fun number() = 20")
            build("20", library)
            library.writeText("fun number() = \"changed\"")
            build("changed", library, main)
            assertTrue(extra.delete())
            build("changed")
        }
    }

    @Test
    fun rebuildsKlibFromCleanAndChangedSources(@TempDir directory: File) {
        for (target in LuaTarget.entries) {
            val stable = directory.resolve("Stable.kt").apply {
                writeText("package sample\ninternal fun stable() = 40")
                if (target == LuaTarget.LUAU) appendText("\nprivate fun buffer(x: Any?) = x is kotlin.lua.LuauBuffer")
            }
            val main = directory.resolve("Main.kt").apply { writeText("package sample\nfun main() = println(stable())") }
            val output = directory.resolve("$target.klib")
            val paths = listOf(ForTestCompileRuntime.stdlibCommonForTests(), stdlibForTarget(target)).joinToString(File.pathSeparator)
            val compiler = K2LuaCompiler()
            fun compile(vararg dirty: File, previous: LuaIncrementalResultsConsumer? = null): LuaIncrementalResultsConsumer {
                val results = LuaIncrementalResultsConsumer()
                val services = Services.Builder().register(IncrementalResultsConsumer::class.java, results)
                if (previous != null) {
                    services.register(IncrementalDataProvider::class.java, object : LuaIncrementalDataProvider {
                        override val compiledPackageParts = previous.packageParts
                        override val serializedIrFiles = previous.irFileData
                        override val serializedIrInlineFiles = previous.irInlineFileData
                        override val nativeTypesByFile = previous.nativeTypesByFile
                    })
                }
                val arguments = compiler.createArguments().apply {
                    luaTarget = target.description
                    libraries = paths
                    relativePathBases = arrayOf(directory.path)
                    incrementalCompilation = true
                    outputFile = output.path
                    freeArgs = dirty.map { it.path }
                }
                val messages = PrintingMessageCollector(System.err, MessageRenderer.PLAIN_FULL_PATHS, false)
                assertEquals(ExitCode.OK, compiler.exec(messages, services.build(), arguments))
                assertEquals(dirty.toSet(), results.packageParts.keys)
                assertEquals(dirty.toSet(), results.irFileData.keys)
                return results
            }

            fun verify(expected: String, nativeTypes: String?) {
                ZipFile(output).use { archive ->
                    val manifest = Properties()
                    archive.getInputStream(archive.getEntry("default/manifest")).use { manifest.load(it) }
                    assertEquals(nativeTypes, manifest.getProperty("lua_required_native_types"))
                }
                val script = directory.resolve("$target.lua")
                checkInvocation(
                    ExitCode.OK, "", "-lua-target", target.description, "-libraries", paths,
                    "-Xinclude=$output", "-Xverify-ir=error", "-output", script.path,
                )
                checkScript(target, script, listOf(expected))
            }

            val initial = compile(stable, main)
            main.writeText("package sample\nfun main() = println(stable() + 2)")
            val changed = compile(main, previous = initial)
            verify("42", if (target == LuaTarget.LUAU) "buffer" else null)
            stable.writeText("package sample\ninternal fun stable() = 41")
            val updated = compile(stable, previous = changed)
            verify("43", null)

            main.writeText("package sample\nfun main() = println(44)")
            val remaining = compile(main, previous = updated)
            assertTrue(stable.delete())
            compile(previous = remaining)
            verify("44", null)
        }
    }

    @Test
    fun checksAllPackagePartsBeforePublishingAKlib(@TempDir directory: File) {
        for (target in LuaTarget.entries) {
            val files = listOf("first", "second").map { name ->
                directory.resolve("$name.kt").apply { writeText("package seats\nfun $name() = 1") }
            }
            val output = directory.resolve("$target.klib")
            val compiler = K2LuaCompiler()
            val messages = PrintingMessageCollector(System.err, MessageRenderer.PLAIN_FULL_PATHS, false)
            fun compile(requestAnotherRound: Boolean) {
                val parts = mutableListOf<File>()
                val checker = object : IncrementalNextRoundChecker {
                    override fun checkProtoChanges(sourceFile: File, packagePartMetadata: ByteArray) {
                        val fragment = parsePackageFragment(packagePartMetadata)
                        assertEquals("seats", fragment.getExtension(KlibMetadataProtoBuf.fqName))
                        parts.add(sourceFile)
                    }

                    override fun shouldGoToNextRound(): Boolean {
                        assertEquals(files.sorted(), parts.sorted())
                        return requestAnotherRound
                    }
                }
                val services = Services.Builder().register(IncrementalNextRoundChecker::class.java, checker).build()
                val arguments = compiler.createArguments().apply {
                    luaTarget = target.description
                    libraries = ForTestCompileRuntime.stdlibCommonForTests().absolutePath
                    incrementalCompilation = true
                    outputFile = output.path
                    freeArgs = files.map { it.path }
                }
                assertEquals(ExitCode.OK, compiler.exec(messages, services, arguments))
            }

            compile(requestAnotherRound = false)
            val previous = output.readBytes()
            files.first().appendText("\nfun added() = 2")
            compile(requestAnotherRound = true)
            assertArrayEquals(previous, output.readBytes())
            compile(requestAnotherRound = false)
            assertFalse(previous.contentEquals(output.readBytes()))
        }
    }

    @Test
    fun recordsKlibDependenciesAcrossKmpFragments(@TempDir directory: File) {
        val common = directory.resolve("Common.kt").apply {
            writeText("package seats\nexpect fun count(): Int\nfun capacity() = count()")
        }
        val leaf = directory.resolve("Seats.kt").apply {
            writeText("package seats\nactual fun count(): Int = 2\nfun available() = capacity()")
        }
        for (target in LuaTarget.entries) {
            val lookups = LookupTrackerImpl(LookupTracker.DO_NOTHING)
            val actuals = ExpectActualTrackerImpl()
            val services = Services.Builder()
                .register(LookupTracker::class.java, lookups)
                .register(ExpectActualTracker::class.java, actuals)
                .build()
            val compiler = K2LuaCompiler()
            val arguments = compiler.createArguments().apply {
                luaTarget = target.description
                libraries = ForTestCompileRuntime.stdlibCommonForTests().absolutePath
                multiPlatform = true
                detailedPerf = true
                fragments = arrayOf("commonMain", "gameMain")
                fragmentRefines = arrayOf("gameMain:commonMain")
                fragmentSources = arrayOf("commonMain:$common", "gameMain:$leaf")
                outputFile = directory.resolve("$target.klib").path
                freeArgs = listOf(common.path, leaf.path)
            }
            val messages = PrintingMessageCollector(System.err, MessageRenderer.PLAIN_FULL_PATHS, false)
            assertEquals(ExitCode.OK, compiler.exec(messages, services, arguments))
            val stats = compiler.defaultPerformanceManager.unitStats
            assertNotNull(stats.initStats)
            assertNotNull(stats.irSerializationStats)
            assertNotNull(stats.klibWritingStats)
            assertTrue(stats.klibElementStats.orEmpty().isNotEmpty())
            assertEquals(setOf(leaf), actuals.expectToActualMap[common])
            assertTrue(leaf.path in lookups.lookups.get(LookupSymbol("capacity", "seats")))
        }
    }

    @Test
    fun checksExpectActualAcrossKmpFragments(@TempDir directory: File) {
        val common = directory.resolve("Common.kt").apply { writeText("expect fun reservationCount(): Int") }
        val leaf = directory.resolve("Seats.kt")
        for (target in LuaTarget.entries) {
            val args = arrayOf(
                "-lua-target", target.description, "-libraries", ForTestCompileRuntime.stdlibCommonForTests().absolutePath,
                "-Xmulti-platform", "-Xrender-internal-diagnostic-names", "-Xfragments=commonMain,gameMain",
                "-Xfragment-refines=gameMain:commonMain", "-Xfragment-sources=commonMain:$common,gameMain:$leaf",
                common.path, leaf.path,
            )
            leaf.writeText("actual fun reservationCount(): Int = 2")
            checkInvocation(ExitCode.COMPILATION_ERROR, "with -output", *args)
            leaf.writeText("actual fun reservationCount(): String = \"two\"")
            checkInvocation(ExitCode.COMPILATION_ERROR, "[EXPECT_ACTUAL_INCOMPATIBLE_RETURN_TYPE]", *args)
        }
    }

    private fun checkScript(target: LuaTarget, script: File, expected: List<String>) {
        val tool = if (target == LuaTarget.LUAU) "luau" else "lua${target.description}"
        System.getProperty("lua.test.$tool")?.let { interpreter ->
            val log = script.resolveSibling("${script.name}.log")
            val process = ProcessBuilder(interpreter, script.path).redirectErrorStream(true).redirectOutput(log).start()
            try {
                assertTrue(process.waitFor(10, TimeUnit.SECONDS), "$tool timed out running $script")
            } finally {
                if (process.isAlive) process.destroyForcibly().waitFor()
            }
            val lines = log.readLines()
            assertEquals(0, process.exitValue(), lines.toString())
            assertEquals(expected, lines)
        }
    }

    @Test
    fun emitsExpressionBodiedMain(@TempDir directory: File) {
        val file = directory.resolve("Main.kt").apply { writeText("fun main() = println(7)") }
        for (target in LuaTarget.entries) {
            val script = directory.resolve("$target.lua")
            checkInvocation(
                ExitCode.OK, "",
                "-lua-target", target.description, "-libraries", ForTestCompileRuntime.stdlibCommonForTests().absolutePath,
                "-output", script.path, file.path,
            )
            assertTrue(script.isFile)
            checkScript(target, script, listOf("7"))
        }
    }

    @Test
    fun returnsFromMainBranch(@TempDir directory: File) {
        val source = directory.resolve("Main.kt").apply {
            writeText("""
                fun main() {
                    var count = 0
                    count += 1
                    if (count == 1) return println("done")
                    println("unreachable")
                }
            """.trimIndent())
        }
        for (target in LuaTarget.entries) {
            val script = directory.resolve("$target.lua")
            checkInvocation(
                ExitCode.OK, "",
                "-lua-target", target.description, "-libraries", ForTestCompileRuntime.stdlibCommonForTests().absolutePath,
                "-Xverify-ir=error", "-output", script.path, source.path,
            )
            checkScript(target, script, listOf("done"))
        }
    }

    @Test
    fun resolvesPrintlnOverloadsBySymbol(@TempDir directory: File) {
        val file = directory.resolve("Print.kt").apply {
            writeText("""
                fun println(n: Int) = kotlin.io.println(n + 1)
                fun main() {
                    kotlin.io.println()
                    println(6)
                    kotlin.io.println(6)
                }
            """.trimIndent())
        }
        for (target in LuaTarget.entries) {
            val script = directory.resolve("$target.lua")
            checkInvocation(
                ExitCode.OK, "",
                "-lua-target", target.description, "-libraries", ForTestCompileRuntime.stdlibCommonForTests().absolutePath,
                "-Xverify-ir=error", "-output", script.path, file.path,
            )
            checkScript(target, script, listOf("", "7", "6"))
            assertTrue("select(" !in script.readText())
        }
    }

    @Test
    fun emitsBeyondTopLevelFunctionLimit(@TempDir directory: File) {
        val file = directory.resolve("Many.kt")
        val script = directory.resolve("many.lua")
        val args = arrayOf(
            "-libraries", ForTestCompileRuntime.stdlibCommonForTests().absolutePath, "-output", script.path, file.path,
        )
        val program = buildString {
            repeat(199) { appendLine("fun helper$it() = $it") }
            appendLine("""
                fun main() {
                    val s: dynamic = "abc"
                    println(s.format("%d", helper7(), *s.byte(s, 2, 1)))
                }
            """.trimIndent())
        }
        for (target in LuaTarget.entries) {
            file.writeText(program)
            checkInvocation(ExitCode.OK, "", "-lua-target", target.description, *args)
            checkScript(target, script, listOf("7"))
            file.appendText("fun extra() = 200\n")
            checkInvocation(ExitCode.OK, "", "-lua-target", target.description, *args)
            assertEquals(201, script.readLines().count { it.startsWith("function chunk.f") })
            checkScript(target, script, listOf("7"))
        }
    }

    @Test
    fun releasesConditionTemporariesInLargeWhen(@TempDir directory: File) {
        val source = directory.resolve("Conditions.kt").apply {
            writeText(buildString {
                appendLine("fun next(counter: IntArray): Int {")
                appendLine("    counter[0] = counter[0] + 1")
                appendLine("    return counter[0]")
                appendLine("}")
                appendLine("fun select(key: Int, counter: IntArray) = when (key) {")
                repeat(240) { appendLine("    next(counter) -> $it") }
                appendLine("    else -> -1")
                appendLine("}")
                appendLine("fun main() {")
                for (key in listOf(1, 32, 33, 240, 241)) {
                    appendLine("    val c$key = intArrayOf(0)")
                    appendLine("    println(select($key, c$key))")
                    appendLine("    println(c$key[0])")
                }
                appendLine("}")
            })
        }
        for (target in LuaTarget.entries) {
            val script = directory.resolve("conditions.lua")
            checkInvocation(
                ExitCode.OK, "", "-lua-target", target.description, "-libraries", ForTestCompileRuntime.stdlibCommonForTests().absolutePath,
                "-output", script.path, source.path,
            )
            checkScript(target, script, listOf("0", "1", "31", "32", "32", "33", "239", "240", "-1", "240"))
        }
    }

    @Test
    fun releasesCallTemporariesBetweenStatements(@TempDir directory: File) {
        val source = directory.resolve("Calls.kt").apply {
            writeText(buildString {
                appendLine("fun consume(values: IntArray, vararg value: Int) { values[0] = values[0] + value[0] }")
                appendLine("fun next(value: Int) = value + 1")
                appendLine("fun main() {")
                appendLine("    val counter = intArrayOf(0)")
                repeat(220) { appendLine("    consume(counter, next($it))") }
                appendLine("    println(counter[0])")
                appendLine("}")
            })
        }
        for (target in LuaTarget.entries) {
            val script = directory.resolve("calls.lua")
            checkInvocation(
                ExitCode.OK, "", "-lua-target", target.description, "-libraries", ForTestCompileRuntime.stdlibCommonForTests().absolutePath,
                "-output", script.path, source.path,
            )
            checkScript(target, script, listOf("24310"))
        }
    }

    @Test
    fun emitsOversizedClosureIntact(@TempDir directory: File) {
        // Code generation remains independent of whether a particular VM can load this closure.
        val source = directory.resolve("Wide.kt").apply {
            writeText(buildString {
                val parameters = (1..61).joinToString { "p$it: Int" }
                appendLine("fun wide($parameters): () -> Unit = {")
                for (i in 1..61) appendLine("    println(p$i)")
                appendLine("}")
                appendLine("fun main() { wide(${(1..61).joinToString()})() }")
            })
        }
        for (target in LuaTarget.entries) {
            val script = directory.resolve("$target.lua")
            checkInvocation(
                ExitCode.OK, "", "-lua-target", target.description, "-Xverify-ir=error",
                "-libraries", ForTestCompileRuntime.stdlibCommonForTests().path,
                "-output", script.path, source.path,
            )
            assertEquals(61, script.readLines().count { "print(" in it })
            if (target == LuaTarget.LUAU) checkScript(target, script, (1..61).map { it.toString() })
        }
    }

    @Test
    fun expandsDynamicResults(@TempDir directory: File) {
        val forward = directory.resolve("Forward.kt").apply {
            writeText("""
                fun forward(send: dynamic, read: dynamic, a: Int, b: Int) {
                    send(a, *read(), b, *read())
                }
            """.trimIndent())
        }
        val file = directory.resolve("Spread.kt").apply {
            writeText("""
                import kotlin.lua.toUtf8

                fun mark(i: Int): Int {
                    println(i)
                    return i
                }
                fun range(s: dynamic, flag: Boolean): dynamic =
                    if (flag) s.find(s, "bc".toUtf8()) else s.find(s, "a".toUtf8())
                fun main() {
                    val s: dynamic = "abcd".toUtf8()
                    val bc = "bc".toUtf8()
                    val a = "a".toUtf8()
                    val (first, _, capture, missing) = s.find(s, "(bc)".toUtf8())
                    println(first)
                    println(capture)
                    println(missing)
                    val stored = range(s, true)
                    val (one, two) = stored
                    println(one)
                    println(two)
                    println(s.sub(s, *range(s, true)))
                    println(s.format("%d:%d:%d:%d:%d".toUtf8(), *s.find(s, bc), 9, *s.find(s, a)))
                    println(s.format("%d".toUtf8(), *s.byte(s, 2, 1), 7))
                    println(s.format("%d:%d:%s".toUtf8(), *s.find(s, bc), s.format("%d:%d:%d".toUtf8(), *s.find(s, a), 9)))
                    println(s.sub(s, mark(1), *s.find(s, "missing".toUtf8()), mark(2)))
                    println(s.sub(s, *(if (false) s.find(s, bc) else s.find(s, a))))
                }
            """.trimIndent())
        }
        val emptyMain = directory.resolve("EmptyMain.kt").apply { writeText("fun main() {}") }
        val metadata = ForTestCompileRuntime.stdlibCommonForTests()
        checkInvocation(
            ExitCode.COMPILATION_ERROR, "missing appendResults", "-lua-target", "luau", "-libraries", metadata.path,
            "-output", directory.resolve("missing.lua").path, forward.path, emptyMain.path,
        )
        for (target in LuaTarget.entries) {
            val libraries = listOf(metadata, stdlibForTarget(target)).joinToString(File.pathSeparator)
            val script = directory.resolve("$target.lua")
            checkInvocation(
                ExitCode.OK, "",
                "-lua-target", target.description, "-libraries", libraries,
                "-Xverify-ir=error", "-output", script.path, forward.path, file.path,
            )
            assertEquals(1, script.readLines().count { it.startsWith("function chunk.packResults(...)") })
            checkScript(target, script, listOf("2", "bc", "null", "2", "null", "bc", "2:3:9:1:1", "7", "2:3:1:1:9", "1", "2", "abcd", "a"))
        }
        checkLuaLibrary(directory, "@LuaExport " + forward.readText().trim(), """
            local function send(...)
                assert(select("#", ...) == 10)
                local a, b, c, d, e, f, g, h, i, j = ...
                assert(a == 7 and b == false and c == nil and d == 3 and e == nil)
                assert(f == 8 and g == false and h == nil and i == 3 and j == nil)
            end
            api.forward(send, function() return false, nil, 3, nil end, 7, 8)
        """)
    }

    @Test
    fun inheritsAcrossDialects(@TempDir directory: File) {
        val metadata = ForTestCompileRuntime.stdlibCommonForTests()
        val source = directory.resolve("Base.kt").apply {
            writeText("""
                package library
                interface Named {
                    fun read(): Int
                    fun next() = read() + 1
                }
                interface Counter {
                    var count: Int
                    fun advance(): Int
                }
                class Holder<T>(val value: T)
                inline fun <reified T> accepts(value: Any?): Boolean = value is T
                open class Base(open val n: Int) : Named {
                    companion object { val start = 4 }
                    var count = 1
                    protected open fun advance() = count
                    fun viaBase() = advance()
                    override fun read() = n
                }
                fun evaluate(x: Named) = x.next()
                fun named(x: Any?) = x is Named
                fun viaCounter(x: Counter): Int {
                    x.count = x.count + 1
                    return x.advance()
                }
            """.trimIndent())
        }
        val library = directory.resolve("base.klib")
        checkInvocation(
            ExitCode.OK, "", "-lua-target", "luau", "-libraries", metadata.path,
            "-output", library.path, source.path,
        )
        val main = directory.resolve("Main.kt").apply {
            writeText("""
                import library.*
                class Child : Base(Holder(Base.start).value), Counter {
                    public override fun advance() = super.advance() + 1
                    override val n get() = super.n + 2
                    override fun read() = super.read() + 3
                }
                fun main() {
                    val child = Child()
                    println(evaluate(child))
                    println(child.next())
                    println(viaCounter(child))
                    println(child.viaBase())
                    println(named(child))
                    println(accepts<Base>(child))
                    println(accepts<Int>(child.n))
                    val erased: Any? = child
                    println(erased is Base)
                    println((erased as? Named) === child)
                    println(child.count)
                }
            """.trimIndent())
        }
        for (target in LuaTarget.entries) {
            val script = directory.resolve("$target.lua")
            checkInvocation(
                ExitCode.OK, "", "-lua-target", target.description,
                "-libraries", listOf(metadata, library).joinToString(File.pathSeparator),
                "-Xverify-ir=error", "-output", script.path, main.path,
            )
            checkScript(target, script, listOf("10", "10", "3", "3", "true", "true", "true", "true", "true", "2"))
        }
    }

    @Test
    fun annotationClassesAreMetadata(@TempDir directory: File) {
        val metadata = ForTestCompileRuntime.stdlibCommonForTests()
        val producer = directory.resolve("Library.kt").apply {
            writeText("""
                package lib

                @Retention(AnnotationRetention.BINARY)
                annotation class Marker(val code: Int)

                @Marker(1)
                fun answer() = 42
            """.trimIndent())
        }
        val library = directory.resolve("lib.klib")
        checkInvocation(
            ExitCode.OK, "", "-lua-target", "luau", "-Xverify-ir=error",
            "-libraries", metadata.path, "-output", library.path, producer.path,
        )
        val source = directory.resolve("Main.kt").apply {
            writeText("""
                annotation class Local {
                    class Container {
                        annotation class Nested

                        @Nested @lib.Marker(2)
                        fun read() = lib.answer()
                    }
                }

                @Local
                fun main() = println(Local.Container().read())
            """.trimIndent())
        }
        for (target in LuaTarget.entries) {
            val script = directory.resolve("$target.lua")
            checkInvocation(
                ExitCode.OK, "", "-lua-target", target.description, "-Xverify-ir=error",
                "-libraries", listOf(metadata, library).joinToString(File.pathSeparator),
                "-output", script.path, source.path,
            )
            checkScript(target, script, listOf("42"))
        }
    }

    @Test
    fun resultAcrossKlibs(@TempDir directory: File) {
        fun libraries(target: LuaTarget) = listOf(ForTestCompileRuntime.stdlibCommonForTests(), stdlibForTarget(target))
        val producer = directory.resolve("Producer.kt").apply {
            writeText("""
                package lib

                fun read(value: Int?): Result<Int?> = runCatching {
                    require(value != 0) { "zero" }
                    value
                }
            """.trimIndent())
        }
        val library = directory.resolve("lib.klib")
        checkInvocation(
            ExitCode.OK, "", "-lua-target", "5.1", "-Xverify-ir=error",
            "-libraries", libraries(LuaTarget.LUA_5_1).joinToString(File.pathSeparator), "-output", library.path, producer.path,
        )
        val consumer = directory.resolve("Consumer.kt").apply {
            writeText("""
                fun main() {
                    println(lib.read(null).isSuccess)
                    println(lib.read(42).getOrThrow())
                    try {
                        lib.read(0).getOrThrow()
                    } catch (e: IllegalArgumentException) {
                        println(e.message)
                    }
                }
            """.trimIndent())
        }
        for (target in LuaTarget.entries) {
            val script = directory.resolve("$target.lua")
            checkInvocation(
                ExitCode.OK, "", "-lua-target", target.description, "-Xverify-ir=error",
                "-libraries", (libraries(target) + library).joinToString(File.pathSeparator),
                "-output", script.path, consumer.path,
            )
            checkScript(target, script, listOf("true", "42", "zero"))
        }
    }

    @Test
    fun suspendAcrossKlibs(@TempDir directory: File) {
        fun libraries(target: LuaTarget) = listOf(ForTestCompileRuntime.stdlibCommonForTests(), stdlibForTarget(target))
        val producer = directory.resolve("Producer.kt").apply {
            writeText("""
                package lib

                import kotlin.coroutines.*

                private lateinit var pending: Continuation<String>

                suspend fun read(): String = suspendCoroutine { pending = it }
                fun complete(value: String) = pending.resume(value)
            """.trimIndent())
        }
        val library = directory.resolve("lib.klib")
        checkInvocation(
            ExitCode.OK, "", "-lua-target", "5.1", "-Xverify-ir=error",
            "-libraries", libraries(LuaTarget.LUA_5_1).joinToString(File.pathSeparator), "-output", library.path, producer.path,
        )
        val consumer = directory.resolve("Consumer.kt").apply {
            writeText("""
                import kotlin.coroutines.*

                fun main() {
                    val block: suspend () -> String = { lib.read() + "K" }
                    block.startCoroutine(Continuation(EmptyCoroutineContext) { println(it.getOrThrow()) })
                    println("waiting")
                    lib.complete("O")
                }
            """.trimIndent())
        }
        for (target in LuaTarget.entries) {
            val script = directory.resolve("$target.lua")
            checkInvocation(
                ExitCode.OK, "", "-lua-target", target.description, "-Xverify-ir=error",
                "-libraries", (libraries(target) + library).joinToString(File.pathSeparator),
                "-output", script.path, consumer.path,
            )
            checkScript(target, script, listOf("waiting", "OK"))
        }
    }

    @Test
    fun linksClassMembersAcrossDialects(@TempDir directory: File) {
        val metadata = ForTestCompileRuntime.stdlibCommonForTests()
        val source = directory.resolve("Meter.kt").apply {
            writeText("""
                package library
                private class Reading(val initial: Int)
                open class Meter(start: Int) {
                    var value = Reading(start).initial
                        set(n) { field = n + 1 }
                    val doubled get() = value + value
                    internal fun reading() = doubled
                    fun read() = reading()
                }
            """.trimIndent())
        }
        val library = directory.resolve("meter.klib")
        checkInvocation(
            ExitCode.OK, "", "-lua-target", "luau", "-libraries", metadata.path,
            "-output", library.path, source.path,
        )
        val main = directory.resolve("Main.kt").apply {
            writeText("""
                import library.Meter
                class Consumer : Meter(5) {
                    fun reading() = -1
                }
                fun advance(meter: Meter): Meter {
                    meter.value++
                    return meter
                }
                fun main() {
                    val meter = Consumer()
                    println(meter.value)
                    println(advance(meter).read())
                    println(meter.doubled)
                    println(meter.equals(meter))
                }
            """.trimIndent())
        }
        for (target in LuaTarget.entries) {
            val script = directory.resolve("$target.lua")
            checkInvocation(
                ExitCode.OK, "", "-lua-target", target.description,
                "-libraries", listOf(metadata, library).joinToString(File.pathSeparator),
                "-Xverify-ir=error", "-output", script.path, main.path,
            )
            checkScript(target, script, listOf("5", "14", "14", "true"))
        }
    }

    @Test
    fun privateFieldsDoNotCaptureKeys(@TempDir directory: File) {
        // Capturing one key per field plus the metatable exceeds Lua 5.1's 60-upvalue limit.
        val source = directory.resolve("Wide.kt").apply {
            writeText(buildString {
                appendLine("class Wide {")
                for (i in 1..60) appendLine("    private val v$i = $i")
                appendLine("    val _Wide_v1 = 100")
                appendLine("    fun sum() = v1 + v60 + _Wide_v1")
                appendLine("}")
                appendLine("fun main() = println(Wide().sum())")
            })
        }
        for (target in LuaTarget.entries) {
            val script = directory.resolve("$target.lua")
            checkInvocation(
                ExitCode.OK, "", "-lua-target", target.description, "-Xverify-ir=error",
                "-libraries", ForTestCompileRuntime.stdlibCommonForTests().path,
                "-output", script.path, source.path,
            )
            checkScript(target, script, listOf("161"))
        }
    }

    @Test
    fun rejectsInvalidExternalArguments(@TempDir directory: File) {
        val source = directory.resolve("Main.kt").apply {
            writeText("""
                import kotlin.lua.*
                external fun invalid(n: Int = 1)
                @LuaStatic fun ordinary() {}
                fun marker(): Int = definedExternally
            """.trimIndent())
        }
        for (target in LuaTarget.entries) {
            val libraries = listOf(ForTestCompileRuntime.stdlibCommonForTests(), stdlibForTarget(target))
            val output = ByteArrayOutputStream()
            val result = PrintStream(output).use {
                K2LuaCompiler().exec(it, "-lua-target", target.description, "-libraries", libraries.joinToString(File.pathSeparator), source.path)
            }
            assertEquals(ExitCode.COMPILATION_ERROR, result, output.toString())
            val errors = output.toString()
            assertTrue("wrong default value for parameter of external function" in errors, errors)
            assertTrue("@LuaStatic requires an external member function" in errors, errors)
            assertTrue("only be used from external declarations" in errors, errors)
        }
    }

    @Test
    fun rejectsNominalExternalTypes(@TempDir directory: File) {
        val source = directory.resolve("Main.kt").apply {
            writeText("""
                external interface Entry
                external class Foo
                fun matches(x: Any) = x is Entry
                fun token() = Entry::class
                inline fun <reified T> has(x: Any) = x is T
                fun test(x: Any) = has<Entry>(x)
            """.trimIndent())
        }
        for (target in LuaTarget.entries) {
            val output = ByteArrayOutputStream()
            val result = PrintStream(output).use {
                K2LuaCompiler().exec(
                    it, "-lua-target", target.description, "-libraries", ForTestCompileRuntime.stdlibCommonForTests().path, source.path
                )
            }
            assertEquals(ExitCode.COMPILATION_ERROR, result, output.toString())
            val errors = output.toString()
            assertTrue("external classes are not supported" in errors, errors)
            assertTrue("cannot check for external interface" in errors, errors)
            assertTrue("cannot refer to external interface from class literal" in errors, errors)
            assertTrue("cannot pass external interface 'Entry' for reified type parameter" in errors, errors)
        }
    }

    @Test
    fun rejectsLuaFunctionImplementations(@TempDir directory: File) {
        val source = directory.resolve("Main.kt").apply {
            writeText("interface Callback : kotlin.lua.LuaFunction")
        }
        for (target in LuaTarget.entries) {
            val libraries = listOf(ForTestCompileRuntime.stdlibCommonForTests(), stdlibForTarget(target))
            checkInvocation(
                ExitCode.COMPILATION_ERROR, "inheriting LuaFunction", "-lua-target", target.description,
                "-libraries", libraries.joinToString(File.pathSeparator), source.path,
            )
        }
    }

    @Test
    fun rejectsUnsupportedFunctionSupertypes(@TempDir directory: File) {
        val source = directory.resolve("Main.kt").apply {
            writeText("""
                abstract class Bare : Function<Int>
                typealias Marker = Function<Int>
                interface Aliased : Marker
                abstract class Both : Function0<Int>, Function1<Int, Int>
                interface First : () -> Int
                interface Second : (Int) -> Int
                abstract class Inherited : First, Second
                interface Async : suspend () -> Unit
                abstract class Mixed : Async, Second
            """.trimIndent())
        }
        for (target in LuaTarget.entries) {
            val output = ByteArrayOutputStream()
            val result = PrintStream(output).use {
                K2LuaCompiler().exec(
                    it, "-lua-target", target.description, "-libraries", ForTestCompileRuntime.stdlibCommonForTests().path, source.path
                )
            }
            assertEquals(ExitCode.COMPILATION_ERROR, result, output.toString())
            val errors = output.toString().lines()
            assertEquals(2, errors.count { "inheriting the Function marker directly" in it }, output.toString())
            assertEquals(3, errors.count { "implementing multiple function signatures" in it }, output.toString())
        }
    }

    @Test
    fun inlineArgumentsReuseImmutableLocals(@TempDir directory: File) {
        val source = directory.resolve("Main.kt").apply {
            writeText("""
                inline fun applyInt(x: Int, f: (Int) -> Int): Int = f(x)
                fun increment(x: Int): Int = applyInt(x) { it + 1 }
                fun main() = println(increment(3))
            """.trimIndent())
        }
        for (target in LuaTarget.entries) {
            val script = directory.resolve("$target.lua")
            checkInvocation(
                ExitCode.OK, "", "-lua-target", target.description, "-Xverify-ir=error",
                "-libraries", ForTestCompileRuntime.stdlibCommonForTests().path,
                "-output", script.path, source.path,
            )
            val code = script.readText()
            assertTrue(!Regex("""(?m)^\s*local v\d+ = v\d+$""").containsMatchIn(code), code)
        }
    }

    @Test
    fun nativeObjectMethods(@TempDir directory: File) {
        checkLuaLibrary(directory, """
            @LuaExport class Probe(@LuaExport.Ignore val equals: Int, @LuaExport.Ignore val hashCode: Int = 42) {
                @LuaExport.Ignore val toString = "probe"
                override fun toString() = toString
                override fun hashCode() = hashCode
                fun hash(value: Any?) = value.hashCode()
                @LuaExport.Ignore fun equals(other: Probe) = false
                override fun equals(other: Any?) = other is Probe && equals == other.equals
                fun same(a: Any?, b: Any?) = a == b
                fun identical(a: Any?, b: Any?) = a === b
                fun overload() = equals(this)
                fun callEquals(t: dynamic, other: dynamic): dynamic = t.equals(t, other)
                fun compareMember(t: dynamic, other: dynamic) = t.equals == other
            }
            @LuaExport fun sample() = Probe(42)
        """, """
            local p, q = api.sample(), api.sample()
            assert(p:equals(q) and not p:overload() and p == q)
            assert(p:hashCode() == 42 and p:hash(q) == 42)
            local text = p:toString()
            assert(type(text) == "table" and tostring(text) == "probe" and tostring(p) == "probe")
            local reads = 0
            local mt = {
                __eq = function(a, b) return a.id == b.id end,
                __index = function(t, key)
                    assert(key == "hashCode")
                    reads = reads + 1
                    return function(self) assert(rawequal(self, t)) return self.id, 99 end
                end
            }
            assert(p:callEquals(p, q) and p:compareMember(p, p.equals))
            local a, b = setmetatable({id = 7}, mt), setmetatable({id = 7}, mt)
            assert(p:same(a, b) and not p:identical(a, b))
            assert(reads == 0)
            local hash, extra = p:hash(a)
            assert(hash == 7 and extra == nil and reads == 1)
            assert(p:hash(b) == hash and reads == 2)
            local plain = {hashCode = setmetatable({}, {__call = function() error("not a function") end})}
            assert(type(p:hash(plain)) == "number" and p:hash(plain) == p:hash(plain))
            assert(not p:same(a, {}) and not p:same(a, p))
            local fake = {equals = function() error("not a Kotlin method") end}
            assert(not p:same(fake, {}))
        """)
    }

    @Test
    fun nativeLongEquality(@TempDir directory: File) {
        checkLuaLibrary(directory, """
            class Token
            fun expose(value: UInt?): dynamic = value
            fun collect(vararg values: dynamic) = values
            @LuaExport fun samples(): Array<Any> = arrayOf<Any>(
                9007199254740993L, 9007199254740992L + 1L, 9007199254740992L, 1L, Token(), Token(),
                9007199254740993uL, 9007199254740992uL + 1uL, 1uL, ULong.MAX_VALUE, -1L,
                collect(ULong.MAX_VALUE, UInt.MAX_VALUE, expose(UInt.MAX_VALUE), expose(null), expose(0u)),
                UInt.MAX_VALUE, -1
            )
        """, """
            local values = api.samples()
            local a, b, low, high, x, y = values[1], values[2], values[3], values[4], values[5], values[6]
            assert(rawequal(a.__eq, x.__eq))
            assert(not rawequal(a, b) and a == b and b == a)
            assert(a:hashCode() == b:hashCode() and x:hashCode() == x:hashCode())
            local text = a:toString()
            assert(type(text) == "table" and tostring(text) == "9007199254740993")
            assert(tostring(x:toString()) == tostring(x))
            assert(a:equals(b) and a ~= low and a ~= high)
            assert(a ~= x and x ~= a and x ~= y and not a:equals(nil))
            local u, v, small, max, minusOne = values[7], values[8], values[9], values[10], values[11]
            assert(rawequal(a.__eq, u.__eq))
            assert(not rawequal(u, v) and u == v and v == u)
            assert(u:equals(v) and u ~= small and u ~= max)
            assert(tostring(a) == "9007199254740993" and tostring(max) == "18446744073709551615")
            assert(a ~= u and u ~= a and max ~= minusOne and minusOne ~= max)
            assert(not a:equals(u) and not u:equals(a))
            local native = values[12]
            assert(native[1] ~= minusOne and native[1] == max)
            assert(native[2] ~= 4294967295 and native[3] == native[2])
            assert(native[4] == nil and tostring(native[5]) == "0")
            assert(values[13] == native[2] and values[13] ~= values[14])
        """)
    }

    @Test
    fun kotlinFunctionsAndNativeCallables(@TempDir directory: File) {
        val source = directory.resolve("Main.kt").apply {
            writeText("""
                fun inspect(value: Any?): Boolean {
                    val cast = value as? Function2<*, *, *>
                    return value is Function<*> && value is Function0<*> && value is Function1<*, *> && cast === value
                }
                fun create(): (dynamic) -> dynamic = { producer -> producer() }
                fun reference(): (Any?) -> Boolean = ::inspect
                fun main() {}
            """.trimIndent())
        }
        for (target in LuaTarget.entries) {
            val script = directory.resolve("$target.lua")
            checkInvocation(
                ExitCode.OK, "", "-lua-target", target.description, "-Xverify-ir=error",
                "-libraries", ForTestCompileRuntime.stdlibCommonForTests().path,
                "-output", script.path, source.path,
            )
            val code = script.readText()
            val inspect = Regex("""local function (f\d+)\(\w+\)""").findAll(code).single().groupValues[1]
            val create = Regex("""local function (f\d+)\(\)""").find(code)!!.groupValues[1]
            val reference = Regex("""local function (f\d+)\(\)""").findAll(code).elementAt(1).groupValues[1]
            script.appendText("""
                local f = $create()
                local function produce() return false, nil, 3, nil end
                assert(type(f) == "function" and $inspect(f))
                assert($inspect(produce) and $inspect(print))
                local function fail() error("unexpected lookup or call") end
                assert($inspect(setmetatable({}, {__call = fail, __index = fail})))
                assert(not $inspect(setmetatable({}, setmetatable({}, {__index = fail}))))
                assert(not $inspect(setmetatable({}, {__call = true})))
                assert(not $inspect(setmetatable({}, {__call = fail, __metatable = false})))
                assert(not $inspect({invoke = fail}) and not $inspect(nil))
                local ref = $reference()
                assert(type(ref) == "table" and $inspect(ref) and ref(f))
                assert(select("#", f(produce)) == 4)
                local a, b, c = f(produce)
                assert(a == false and b == nil and c == 3)
                print("OK")
            """.trimIndent())
            checkScript(target, script, listOf("OK"))
        }
    }

    @Test
    fun intArithmeticAgainstJvm(@TempDir directory: File) {
        val edges = listOf(Int.MIN_VALUE, Int.MIN_VALUE + 1, -33, -1, 0, 1, 31, 32, 65537, Int.MAX_VALUE)
        val pairs = edges.flatMap { a -> edges.filter { it != 0 }.map { b -> a to b } }
        val expected = pairs.flatMap { [a, b] ->
            listOf(a * b, a / b, a % b, a and b, a or b, a xor b, a.inv(), a shl b, a shr b, a ushr b)
        }
        val source = directory.resolve("Main.kt")
        val metadata = ForTestCompileRuntime.stdlibCommonForTests()
        for (target in LuaTarget.entries) {
            val script = directory.resolve("$target.lua")
            source.writeText("""
                fun arithmetic(a: Int, b: Int) {
                    println(a * b)
                    println(a / b)
                    println(a % b)
                    println(a and b)
                    println(a or b)
                    println(a xor b)
                    println(a.inv())
                    println(a shl b)
                    println(a shr b)
                    println(a ushr b)
                }
                fun main() {
                    ${pairs.joinToString("\n") { [a, b] -> "arithmetic($a, $b)" }}
                }
            """.trimIndent())
            checkInvocation(
                ExitCode.OK, "", "-lua-target", target.description, "-libraries", metadata.path,
                "-output", script.path, source.path,
            )
            checkScript(target, script, expected.map { it.toString() })
        }
    }

    @Test
    fun intConstantOperands(@TempDir directory: File) {
        val source = directory.resolve("Main.kt")
        val metadata = ForTestCompileRuntime.stdlibCommonForTests()
        val values = listOf(Int.MIN_VALUE, -1, 0, 1, Int.MAX_VALUE)
        val expected = values.flatMap { listOf(it * 4194303, -4194303 * it, it / -3, it % 3) }
        source.writeText("""
            fun arithmetic(n: Int) {
                println(n * 4194303)
                println(-4194303 * n)
                println(n / -3)
                println(n % 3)
            }
            fun main() {
                ${values.joinToString("\n") { "arithmetic($it)" }}
            }
        """.trimIndent())
        for (target in LuaTarget.entries) {
            val script = directory.resolve("$target.lua")
            // A zero check would require linking the exception runtime.
            checkInvocation(
                ExitCode.OK, "", "-lua-target", target.description, "-libraries", metadata.path,
                "-Xinteger-division-check", "-output", script.path, source.path,
            )
            assertTrue("65536" !in script.readText(), "Small constant products should not need split words")
            checkScript(target, script, expected.map { it.toString() })
        }
    }

    @Test
    fun integerDivisionCheck(@TempDir directory: File) {
        val source = directory.resolve("Main.kt")
        val metadata = ForTestCompileRuntime.stdlibCommonForTests()
        for (target in LuaTarget.entries) {
            val libraries = metadata.path + File.pathSeparator + stdlibForTarget(target).path
            val script = directory.resolve("$target.lua")
            val operations = """
                fun quotient(a: Int, b: Int) = a / b
                fun remainder(a: Int, b: Int) = a % b
            """.trimIndent()
            // With checks disabled, neither operation needs the exception runtime.
            source.writeText(operations + "\nfun main() = println(quotient(-7, 3) + remainder(-7, 3))")
            checkInvocation(
                ExitCode.OK, "", "-lua-target", target.description, "-libraries", metadata.path,
                "-output", script.path, source.path,
            )
            checkScript(target, script, listOf("-3"))

            source.writeText(operations + "\n" + """
                fun test(zero: Int): Int {
                    try {
                        return (UInt.MAX_VALUE / zero.toUInt()).toInt()
                    } catch (e: ArithmeticException) {}
                    try {
                        return (ULong.MAX_VALUE / zero.toULong()).toInt()
                    } catch (e: ArithmeticException) {}
                    try {
                        return (1uL % zero.toULong()).toInt()
                    } catch (e: ArithmeticException) {}
                    try {
                        @Suppress("RETURN_VALUE_NOT_USED")
                        1L / zero
                        return 2
                    } catch (e: ArithmeticException) {}
                    try {
                        return (1 % zero.toLong()).toInt()
                    } catch (e: ArithmeticException) {}
                    try {
                        return 1.toShort() / zero.toByte()
                    } catch (e: ArithmeticException) {}
                    try {
                        return 1.toByte() % zero.toShort()
                    } catch (e: ArithmeticException) {}
                    try {
                        @Suppress("RETURN_VALUE_NOT_USED") // A discarded result must still check the divisor.
                        1 / zero
                        return 1
                    } catch (e: ArithmeticException) {}
                    try {
                        return remainder(2, zero)
                    } catch (e: ArithmeticException) {
                        return quotient(-7, 3) + remainder(-7, 3)
                    }
                }
                fun main() = println(test(0))
            """.trimIndent())
            checkInvocation(
                ExitCode.OK, "", "-lua-target", target.description, "-libraries", libraries,
                "-Xinteger-division-check", "-Xverify-ir=error", "-output", script.path, source.path,
            )
            checkScript(target, script, listOf("-3"))
        }
    }

    @Test
    fun arrayRangeChecks(@TempDir directory: File) {
        val source = directory.resolve("Main.kt")
        val metadata = ForTestCompileRuntime.stdlibCommonForTests()
        for (target in LuaTarget.entries) {
            val runtime = stdlibForTarget(target)
            val script = directory.resolve("$target.lua")
            fun compile(body: String, checked: Boolean, libraries: String = metadata.path) {
                source.writeText("""
                    fun copy(a: IntArray, b: IntArray, index: Int) {
                        $body
                    }
                    fun main() {}
                """.trimIndent())
                checkInvocation(
                    ExitCode.OK, "", "-lua-target", target.description, "-libraries", libraries,
                    *if (checked) arrayOf("-Xlua-enable-array-range-checks") else emptyArray(),
                    "-Xverify-ir=error", "-output", script.path, source.path,
                )
            }

            // No runtime KLIB means any emitted bounds failure path would fail to link.
            compile("a[index] = b[index]", checked = false)
            compile("for (i in a.indices.reversed() step 2) a[i] = a[i] + 1", checked = true)
            compile("for (i in 0 until a.size) a[i] = i", checked = true)
            compile("for (i in 0..<a.size) a[i] = i", checked = true)
            compile("if (index in a.indices) a[index] = index", checked = true)
            compile("for ((i, n) in a.withIndex()) a[i] = n", checked = true)
            val libraries = metadata.path + File.pathSeparator + runtime.path
            // The linked UTF-8 codec also writes to arrays. Measure only the checks added by copy.
            fun checkCount() = script.readLines().count { " >= 0" in it && " < " in it }
            compile("", checked = true, libraries = libraries)
            val runtimeChecks = checkCount()
            for (body in listOf(
                "for (i in a.indices) b[i] = a[i]",
                "for (i in a.indices) a[i + 1] = i",
                "var current = a; for (i in current.indices) { current = b; current[i] = i }",
                "for (i in 0..a.size) a[i] = i",
            )) {
                compile(body, checked = true, libraries = libraries)
                assertEquals(1, checkCount() - runtimeChecks, body)
            }
        }
    }

    @Test
    fun denseArrayTraversal(@TempDir directory: File) {
        val source = directory.resolve("Main.kt").apply {
            writeText("""
                value class Maybe(val value: Int?)

                fun count(values: Array<Int>): Int {
                    var n = 0
                    for (x in values) n++
                    return n
                }

                fun main() {
                    var total = 0
                    for (flag in arrayOf(true, false, true)) {
                        if (!flag) continue
                        total++
                    }
                    val dense = arrayOf(3, 5, 7)
                    for ((i, value) in dense.withIndex()) total += i * value
                    println(total)

                    for (v in arrayOf(Maybe(null), Maybe(4))) println(v.value ?: -1)
                    val holes = arrayOf<Int?>(1, 2, 3)
                    val alias = holes
                    for (v in holes) {
                        alias[1] = null
                        println(v ?: -1)
                    }
                    val extra = arrayOf(1, 2)
                    extra[2] = 3
                    println(count(extra))
                    for (v in arrayOf(1, null, 2, null)) println(v ?: -1)
                    for (v in intArrayOf(9)) println(v)
                }
            """.trimIndent())
        }
        for (target in LuaTarget.entries) {
            val libraries = listOf(ForTestCompileRuntime.stdlibCommonForTests(), stdlibForTarget(target))
            val script = directory.resolve("$target.lua")
            checkInvocation(
                ExitCode.OK, "", "-lua-target", target.description, "-Xverify-ir=error",
                "-libraries", libraries.joinToString(File.pathSeparator), "-output", script.path, source.path,
            )
            val loops = script.readLines().count { " in ipairs(" in it }
            assertEquals(if (target == LuaTarget.LUAU) 2 else 0, loops, target.description)
            checkScript(target, script, listOf("21", "-1", "4", "1", "-1", "3", "2", "1", "-1", "2", "-1", "9"))
        }
    }

    @Test
    fun primitiveArrayDefaultFill(@TempDir directory: File) {
        val source = directory.resolve("Main.kt").apply {
            writeText("""
                fun main() {
                    var calls = 0
                    val flags = BooleanArray(++calls)
                    println(flags[0])
                    println(IntArray(0).size)
                    val values = IntArray(3) { calls++; it + calls }
                    println(values[2])
                    println(calls)
                    try {
                        IntArray(-1)
                        println("missing failure")
                    } catch (e: IllegalArgumentException) {
                        println("OK")
                    }
                }
            """.trimIndent())
        }
        for (target in LuaTarget.entries) {
            val libraries = listOf(ForTestCompileRuntime.stdlibCommonForTests(), stdlibForTarget(target))
            val script = directory.resolve("$target.lua")
            checkInvocation(
                ExitCode.OK, "", "-lua-target", target.description, "-Xverify-ir=error",
                "-libraries", libraries.joinToString(File.pathSeparator), "-output", script.path, source.path,
            )
            assertEquals(target == LuaTarget.LUAU, "table.create(" in script.readText())
            checkScript(target, script, listOf("false", "0", "6", "4", "OK"))
        }
    }

    @Test
    fun primitiveArrayStorageAndDefaultNumericChecks(@TempDir directory: File) {
        checkLuaLibrary(directory, """
            @LuaExport fun ints() = intArrayOf(Int.MIN_VALUE, 0, Int.MAX_VALUE)
            @LuaExport fun doubles() = doubleArrayOf(1.0, -0.0)
            @LuaExport fun zeros() = DoubleArray(2)
            @LuaExport fun rounded(value: Float): FloatArray {
                val a = FloatArray(2)
                a[1] = value
                return a
            }
            @LuaExport fun read(a: IntArray, i: Int) = a[i]
            @LuaExport fun write(a: IntArray, i: Int, value: Int) { a[i] = value }
            @LuaExport fun isInts(x: Any?) = x is IntArray
            @LuaExport fun isDoubles(x: Any?) = x is DoubleArray
            @LuaExport fun integral(x: Any?) = x is Byte
            @LuaExport fun floating(x: Any?) = x is Double
        """, """
            local a, b = api.ints(), api.doubles()
            assert(api.isInts(a) and not api.isInts(b) and api.isDoubles(b) and not api.isDoubles(a))
            assert(not api.isInts({n = 3, 1, 2, 3}))
            assert(a.size == 3 and a.n == 3 and a[1] == -2147483648 and a[3] == 2147483647)
            a[1] = 10
            assert(api.read(a, 0) == 10)
            api.write(a, 2, 20)
            assert(a[3] == 20)
            assert(b.n == 2 and b[1] == 1 and 1 / b[2] == -math.huge)
            local d, f = api.zeros(), api.rounded(16777217)
            assert(d[1] == 0 and d[2] == 0 and f[1] == 0 and f[2] == 16777216)
            if math.type then
                assert(math.type(d[1]) == "float" and math.type(f[1]) == "float")
                assert(math.type(b[1]) == "float" and math.type(a[1]) == "integer")
            end
            assert(api.integral(300) and api.floating(300))
            assert(api.integral(0.5) and api.floating(0.5))
            assert(not api.integral("1") and not api.floating(nil))
        """)
    }

    @Test
    fun exportedCollectionOverride(@TempDir directory: File) {
        checkLuaLibrary(directory, """
            @LuaExport
            class CountingMap : LinkedHashMap<Int?, Int?>() {
                private var writes = 0
                fun count() = writes
                override fun put(key: Int?, value: Int?): Int? {
                    writes++
                    return super.put(key, value)
                }
            }

            @LuaExport fun write(map: MutableMap<Int?, Int?>) = map.put(1, 7)
            @LuaExport fun verify(map: CountingMap): Boolean {
                if (map[1] != 8 || map.size != 3 || map.keys.toList() != listOf(1, null, 0)) return false
                if (map.entries.any { it.key != 1 && it.value != null }) return false
                map.remove(null)
                return !map.containsKey(null) && map.containsKey(0) && map[0] == null
            }
        """, """
            local counts = api.CountingMap()
            assert(api.write(counts) == nil and counts:count() == 1)
            assert(counts:put(1, 8) == 7 and counts:count() == 2)
            counts:put(nil, nil)
            counts:put(0, nil)
            assert(counts:count() == 4 and api.verify(counts))
        """)
    }

    @Test
    fun sharedArrayStorage(@TempDir directory: File) {
        checkLuaLibrary(directory, """
            @LuaExport fun adopt(t: LuaTable) = t.asArray()
            @LuaExport fun sized(t: LuaTable, n: Int) = t.asArray(n)
            @LuaExport fun expose(a: Array<dynamic>) = a.asLuaTable()
            @LuaExport fun remove(a: Array<dynamic>) { a[0] = null }
            @LuaExport fun first(a: Array<dynamic>) = a[0]
        """, """
            local a = {[1] = 1, [3] = false, n = 4}
            assert(rawequal(api.adopt(a), a) and a.size == 4)
            assert(rawequal(api.expose(a), a))
            api.remove(a)
            assert(a[1] == nil and a.size == 4)
            a[1] = 42
            assert(api.first(a) == 42 and rawequal(api.adopt(a), a))
            assert(not pcall(api.sized, a, 2) and a.size == 4)
            assert(api.adopt({false, true, nil, 42}).size == 2)
            assert(api.sized({n = 1}, 5).size == 5)
            assert(api.adopt({}).size == 0)
            assert(not pcall(api.sized, {}, -1))
            assert(not pcall(api.adopt, {size = 10}))
            assert(not pcall(api.adopt, {n = 1.5}))
            assert(not pcall(api.adopt, setmetatable({}, {})))
            assert(not pcall(api.adopt, {n = "2"}))
            assert(not pcall(api.adopt, {n = -1}))
            assert(not pcall(api.adopt, {n = 2147483648}))
            assert(not pcall(api.adopt, {n = 0/0}))
            assert(not pcall(api.adopt, setmetatable({}, {__metatable = false})))
            if table.freeze then assert(not pcall(api.adopt, table.freeze({}))) end
        """)
    }

    @Test
    fun arrayStorageBoundary(@TempDir directory: File) {
        val source = directory.resolve("Main.kt").apply {
            writeText("""
                fun create() = arrayOf<Int?>(1, null, 3, null)
                fun main() {}
            """.trimIndent())
        }
        for (target in LuaTarget.entries) {
            val script = directory.resolve("$target.lua")
            checkInvocation(
                ExitCode.OK, "", "-lua-target", target.description, "-Xverify-ir=error",
                "-libraries", ForTestCompileRuntime.stdlibCommonForTests().path,
                "-output", script.path, source.path,
            )
            val code = script.readText()
            val create = Regex("""local function (f\d+)\(\)""").find(code)!!.groupValues[1]
            val runner = directory.resolve("$target-run.lua")
            runner.writeText(code + """
                local a = $create()
                assert(getmetatable(a) == getmetatable($create()))
                assert(rawget(a, "n") == 4 and a.size == 4)
                assert(rawget(a, 1) == 1 and rawget(a, 3) == 3)
                assert(rawget(a, 2) == nil and rawget(a, 4) == nil)
                assert(not pcall(function() a.size = 1 end))
                a[-1], a[0], a[2], a[3] = 7, 8, false, nil
                assert(a[-1] == 7 and a[0] == 8 and a[2] == false and a[3] == nil and a.size == 4)
                print("OK")
            """.trimIndent())
            checkScript(target, runner, listOf("OK"))
        }
    }

    @Test
    fun nominalChecksRejectForeignTables(@TempDir directory: File) {
        val source = directory.resolve("Main.kt").apply {
            writeText("""
                class Item(val count: Int)
                fun inspect(value: Any?) = value is Item
                fun create() = Item(1)
                fun main() {}
            """.trimIndent())
        }
        for (target in LuaTarget.entries) {
            val script = directory.resolve("$target.lua")
            checkInvocation(
                ExitCode.OK, "", "-lua-target", target.description, "-Xverify-ir=error",
                "-libraries", ForTestCompileRuntime.stdlibCommonForTests().path,
                "-output", script.path, source.path,
            )
            val code = script.readText()
            val inspect = Regex("""local function (f\d+)\(\w+\)""").findAll(code).single().groupValues[1]
            val create = Regex("""local function (\w+)\(\)""").find(code)!!.groupValues[1]
            val runner = directory.resolve("$target-run.lua")
            runner.writeText(code + """
                local item = $create()
                assert($inspect(item))
                assert(not $inspect({count = 1}))
                assert(not $inspect(setmetatable({}, {__index = function() error("unexpected lookup") end})))
                assert(not $inspect(setmetatable({}, {__metatable = getmetatable(item)})))
                print("OK")
            """.trimIndent())
            checkScript(target, runner, listOf("OK"))
        }
    }

    @Test
    fun classLayout(@TempDir directory: File) {
        val source = directory.resolve("Main.kt").apply {
            writeText("""
                class Other
                class Person(var age: Int?) {
                    fun hasAge() = age != null
                    val isKnown get() = hasAge()
                    var count = 0
                        set(n) { field = n + 1 }
                }
                fun inspect(check: dynamic) {
                    val a = Person(1)
                    val b = Person(null)
                    check(a, b, Other())
                    a.age = null
                    b.age = 2
                    check(b, a, Other())
                }
                fun main() {}
            """.trimIndent())
        }
        for (target in LuaTarget.entries) {
            val script = directory.resolve("$target.lua")
            checkInvocation(
                ExitCode.OK, "", "-lua-target", target.description, "-Xverify-ir=error",
                "-libraries", ForTestCompileRuntime.stdlibCommonForTests().path,
                "-output", script.path, source.path,
            )
            val code = script.readText()
            val inspect = Regex("""local function (f\d+)\(\w+\)""").findAll(code).single().groupValues[1]
            val runner = directory.resolve("$target-run.lua")
            runner.writeText(code + """
                $inspect(function(a, b, other)
                    assert(type(a.__eq) == "function" and rawequal(a.__eq, other.__eq))
                    assert(a:equals(a) and not a:equals(b) and not a:equals(other))
                    assert(a.__eq(a, a) and not a.__eq(a, b) and a ~= other)
                    assert(a.__eq({equals = function(self, x) return x == 17 end}, 17))
                    local Person = getmetatable(a)
                    assert(rawequal(Person, getmetatable(b)))
                    assert(rawequal(a.__index, b.__index) and not rawequal(a.__index, Person))
                    assert(rawequal(a.hasAge, b.hasAge))
                    assert(not pcall(setmetatable, a, {}))
                    assert(not pcall(function() a() end))
                    Person.age = 99
                    assert(a:hasAge() and not b:hasAge() and rawget(b, "age") == nil)
                    assert(rawequal(getmetatable(Person(3)), Person))
                    assert(a:isKnown() and not b:isKnown())
                    a:setCount(1)
                    a:setCount(a:getCount())
                    assert(a:getCount() == 3 and rawget(a, "count") == nil)
                    print(a.age)
                end)
            """.trimIndent())
            checkScript(target, runner, listOf("1", "2"))
        }
    }

    @Test
    fun protectedCallsPreserveErrorsAndResults(@TempDir directory: File) {
        val source = directory.resolve("Errors.kt").apply {
            writeText("""
                fun raise(producer: dynamic): Nothing = throw producer()
                fun escape(operation: dynamic, clean: dynamic, flag: Boolean, fallback: dynamic): dynamic {
                    try {
                        if (flag) return operation()
                    } finally {
                        clean()
                    }
                    return fallback()
                }
                fun relay(operation: dynamic, cleanup: dynamic): dynamic = try {
                    operation()
                } catch (e: dynamic) {
                    throw e
                } finally {
                    cleanup()
                }
                fun attempt(operation: dynamic, handle: dynamic, cleanup: dynamic): dynamic = try {
                    operation()
                } catch (e: dynamic) {
                    handle(e)
                } finally {
                    cleanup()
                }
                fun main() {}
            """.trimIndent())
        }
        for (target in LuaTarget.entries) {
            val script = directory.resolve("$target.lua")
            checkInvocation(
                ExitCode.OK, "", "-lua-target", target.description, "-Xverify-ir=error",
                "-libraries", ForTestCompileRuntime.stdlibCommonForTests().path,
                "-output", script.path, source.path,
            )
            val code = script.readText()
            fun entry(arity: Int): String {
                val parameters = List(arity) { """\w+""" }.joinToString()
                return Regex("""^local function (\w+)\($parameters\)""", RegexOption.MULTILINE).findAll(code).single().groupValues[1]
            }
            val runner = directory.resolve("$target-run.lua")
            runner.writeText(code + """
                local raise, relay, attempt = ${entry(1)}, ${entry(2)}, ${entry(3)}
                local original, replacement = {}, {}
                local function fails(expected, f, ...)
                    local ok, value = pcall(f, ...)
                    assert(not ok and rawequal(value, expected))
                end
                fails(nil, raise, function() end)
                fails(false, raise, function() return false, 2 end)
                fails("exact", raise, function() return "exact" end)
                fails(original, raise, function() return original, 2 end)

                local trace = ""
                local function fail() error(original, 0) end
                local function clean() trace = trace .. "c" return 42 end
                local function recover(e)
                    assert(rawequal(e, original))
                    trace = trace .. "h"
                    return false, nil, 3, nil
                end
                local function check(...)
                    assert(select("#", ...) == 4)
                    local a, b, c, d = ...
                    assert(a == false and b == nil and c == 3 and d == nil)
                end
                check(attempt(function() return false, nil, 3, nil end, fail, clean))
                check(attempt(fail, recover, clean))
                check(${entry(4)}(function() return false, nil, 3, nil end, function() end, true, fail))
                assert(select("#", attempt(function() end, fail, clean)) == 0)
                assert(select("#", attempt(function() return nil end, fail, clean)) == 1)
                fails(original, relay, fail, clean)
                fails(nil, relay, function() error(nil, 0) end, clean)
                fails(false, relay, function() error(false, 0) end, clean)
                fails(replacement, attempt, fail, function() error(replacement, 0) end, clean)
                fails(replacement, relay, fail, function() error(replacement, 0) end)
                assert(trace == "chccccccc")
                print("OK")
            """.trimIndent())
            checkScript(target, runner, listOf("OK"))
        }
    }

    @Test
    fun protectedControlFlow(@TempDir directory: File) {
        val source = directory.resolve("Cleanup.kt")
        val script = directory.resolve("cleanup.lua")
        for (target in LuaTarget.entries) {
            val args = arrayOf(
                "-lua-target", target.description, "-Xverify-ir=error",
                "-libraries", ForTestCompileRuntime.stdlibCommonForTests().path,
                "-output", script.path, source.path,
            )
            source.writeText("""
                fun propagate(t: Throwable): Nothing = throw t
                fun nested(payload: dynamic): Int = try {
                    try {
                        throw payload
                    } finally {
                        println(1)
                    }
                } catch (e: dynamic) {
                    println(e)
                    3
                } finally {
                    println(2)
                }
                fun replace(payload: dynamic): Int {
                    try {
                        throw payload
                    } finally {
                        return 4
                    }
                }
                fun main() {
                    println(nested(false))
                    println(replace(null))
                }
            """.trimIndent())
            checkInvocation(ExitCode.OK, "", *args)
            checkScript(target, script, listOf("1", "false", "2", "3", "4"))
            val original = script.readText()
            for ([body, diagnostic] in listOf(
                "try { println(1) } catch (t: Throwable) {}" to "type check for Throwable",
            )) {
                source.writeText("fun run(b: Boolean) { $body }\nfun main() = run(true)")
                checkInvocation(ExitCode.COMPILATION_ERROR, diagnostic, *args)
                assertEquals(original, script.readText())
            }
        }
    }

    @Test
    fun dynamicOperators(@TempDir directory: File) {
        val source = directory.resolve("Main.kt").apply {
            writeText("""
                fun evaluate(t: dynamic) {
                    t.verify(t.a == t.b, t.a !== t.b, t.a === t.a, t.a < t.b)
                    t.difference(t.next() - t.next())
                    t.a + t.b
                    t.target()[t.key()] += t.rhs()
                    t.before = t.target()[t.key()]++
                    t.after = --t.target().n
                }
                fun main() {}
            """.trimIndent())
        }
        for (target in LuaTarget.entries) {
            val script = directory.resolve("$target.lua")
            checkInvocation(
                ExitCode.OK, "", "-lua-target", target.description, "-Xverify-ir=error",
                "-libraries", ForTestCompileRuntime.stdlibCommonForTests().path,
                "-output", script.path, source.path,
            )
            val entry = Regex("""local function (f\d+)\(\w+\)""").findAll(script.readText()).single().groupValues[1]
            script.appendText("""
                local calls = 0
                local mt = {
                    __eq = function() calls = calls + 1 return true end,
                    __lt = function(a, b) return a.id < b.id end,
                    __add = function(a, b) calls = calls + 1 return a.id + b.id end,
                    __sub = function(a, b) return a.id - b.id end,
                }
                local t = {a = setmetatable({id = 1}, mt), b = setmetatable({id = 2}, mt)}
                t.verify = function(eq, distinct, same, less)
                    assert(eq and distinct and same and less and calls == 1)
                end
                local next = 0
                t.next = function() next = next + 1 if next == 1 then return t.a else return t.b end end
                t.difference = function(d) assert(d == -1 and next == 2) end
                local events, number = {}, 5
                local function event(name) events[#events + 1] = name end
                local proxy = setmetatable({}, {
                    __index = function(_, k) assert(k == "n") event("read") return number end,
                    __newindex = function(_, k, v) assert(k == "n") event("write") number = v end,
                })
                t.target = function() event("target") return proxy end
                t.key = function() event("key") return "n" end
                t.rhs = function() event("rhs") return 2, 88 end
                $entry(t)
                assert(table.concat(events, ",") == "target,key,read,rhs,write,target,key,read,write,target,read,write")
                assert(t.before == 7 and t.after == 7 and number == 7)
                assert(calls == 2)
                print("OK")
            """.trimIndent())
            checkScript(target, script, listOf("OK"))
        }
    }

    @Test
    fun dynamicWrites(@TempDir directory: File) {
        val source = directory.resolve("Main.kt").apply {
            writeText("""
                import kotlin.lua.LuaExport

                @LuaExport fun mutate(t: dynamic) {
                    t.receiver()[t.key()] = t.value()
                    t.child.end = false
                    t[-1] = t[0]
                    t[0] = null
                    t.name = t.value()
                    var key = 4
                    t[key] = key++
                    t.child.after = key
                    val word: dynamic = UInt.MAX_VALUE
                    t.child[word] = UByte.MAX_VALUE
                    t.child.word = word
                    t.verify(UShort.MAX_VALUE, UInt.MAX_VALUE, t.child[word])
                }
            """.trimIndent())
        }
        for (target in LuaTarget.entries) {
            val libraries = listOf(ForTestCompileRuntime.stdlibCommonForTests(), stdlibForTarget(target))
            val script = directory.resolve("$target.lua")
            checkInvocation(
                ExitCode.OK, "", "-lua-target", target.description, "-Xverify-ir=error",
                "-libraries", libraries.joinToString(File.pathSeparator),
                "-output", script.path, source.path,
            )
            val runner = directory.resolve("$target-run.lua")
            runner.writeText("""
                local api = (function()
                ${script.readText()}
                end)()
                local t = { child = {} }
                t.receiver = function() print("receiver") return t end
                t.key = function() print("key") return 0 end
                t.value = function() print("value") return 42, 99 end
                t.verify = function(s, u, b)
                    assert(type(s) == "table" and type(u) == "table" and type(b) == "table")
                    assert(tostring(s) == "65535" and tostring(u) == "4294967295" and tostring(b) == "255")
                    -- Native table keys use identity even when two boxes compare equal.
                    assert(t.child[t.child.word] == b and t.child[-1] == nil)
                    assert(t.child.word == u and t.child[4294967295] == nil)
                end
                setmetatable(t, {
                    __index = function() error("unexpected read") end,
                    __newindex = function(self, key, value)
                        print(key)
                        rawset(self, key, value)
                    end
                })
                api.mutate(t)
                assert(t.child["end"] == false and t.child.after == 5 and t.name == 42)
                assert(t[-1] == 42 and rawget(t, 0) == nil and t[4] == 4)
            """.trimIndent())
            checkScript(target, runner, listOf("receiver", "key", "value", "0", "-1", "value", "name", "4"))
        }
    }

    @Test
    fun dynamicCalls(@TempDir directory: File) {
        val file = directory.resolve("Dynamic.kt").apply {
            writeText("""
                import kotlin.lua.toUtf8

                fun find(s: dynamic): dynamic = s.find(s, "bc".toUtf8())
                fun show(n: dynamic): dynamic {
                    println(n)
                    return n
                }
                fun main() {
                    val s: dynamic = "abcd".toUtf8()
                    val sub = s.sub
                    println(sub(s, 2, 3))
                    println(s.sub(text = s, first = 2, last = 3))
                    println(s.end)
                    println(s["sub".toUtf8()](s, 3))
                    println(s[show("sub".toUtf8())](s, find(s)))
                    s.sub(s, show(4))
                    println(s.sub(s, show(1), show(2)))
                    println(find(s))
                    show(s.find(s, "cd".toUtf8()))
                    val stored = find(s)
                    println(stored)
                }
            """.trimIndent())
        }
        for (target in LuaTarget.entries) {
            val libraries = listOf(ForTestCompileRuntime.stdlibCommonForTests(), stdlibForTarget(target)).joinToString(File.pathSeparator)
            val script = directory.resolve("$target.lua")
            checkInvocation(
                ExitCode.OK, "",
                "-lua-target", target.description, "-libraries", libraries,
                "-Xverify-ir=error", "-output", script.path, file.path,
            )
            checkScript(target, script, listOf("bc", "bc", "null", "cd", "sub", "bcd", "4", "1", "2", "ab", "2", "3", "2"))
        }
    }

    @Test
    fun evaluatesCallsInSourceOrder(@TempDir directory: File) {
        val file = directory.resolve("Program.kt")
        val script = directory.resolve("output directory/calls.lua")
        for (target in LuaTarget.entries) {
            val args = arrayOf(
                "-lua-target", target.description, "-libraries", ForTestCompileRuntime.stdlibCommonForTests().absolutePath,
                "-Xverify-ir=error", "-output", script.path, file.path,
            )
            file.writeText("""
                fun record(n: Int): Int {
                    println(n)
                    return n
                }
                fun subtract(first: Int, second: Int) = first - second
                fun report(n: Int) {
                    if (n == 0) return
                    record(n)
                }
                fun runCalls() = report(5)
                fun main() {
                    println(subtract(record(1), record(2)))
                    println(subtract(second = record(3), first = record(4)))
                    report(0)
                    runCalls()
                }
            """.trimIndent())
            checkInvocation(ExitCode.OK, "", *args)
            checkScript(target, script, listOf("1", "2", "-1", "3", "4", "1", "5"))
        }
    }

    @Test
    fun reportsUnwritableOutputs(@TempDir directory: File) {
        val source = directory.resolve("Main.kt").apply { writeText("fun main() {}") }
        val parent = directory.resolve("occupied").apply { writeText("keep") }
        for (target in LuaTarget.entries) {
            val args = arrayOf(
                "-lua-target", target.description, "-libraries", ForTestCompileRuntime.stdlibCommonForTests().absolutePath,
                source.path, "-output",
            )
            checkInvocation(ExitCode.COMPILATION_ERROR, "Cannot write Lua script", *args, parent.resolve("main.lua").path)
            checkInvocation(ExitCode.COMPILATION_ERROR, "Cannot write Kotlin/Lua library", *args, parent.resolve("lib.klib").path)
            assertEquals("keep", parent.readText())
            assertEquals(setOf(source, parent), directory.listFiles()!!.toSet())
        }
    }

    @Test
    fun emitsExecutableScript(@TempDir directory: File) {
        val file = directory.resolve("Program.kt")
        val script = directory.resolve("output directory/seating.lua")
        for (target in LuaTarget.entries) {
            val args = arrayOf(
                "-lua-target", target.description, "-libraries", ForTestCompileRuntime.stdlibCommonForTests().absolutePath,
                "-Xverify-ir=error", "-output", script.path, file.path,
            )
            file.writeText("""
                fun main() {
                    println("λ😀")
                    println(seatsLeft(12, 5))
                    println(seatsLeft(-2147483648, 1))
                    println(add(2147483647, 1))
                }
                fun seatsLeft(end: Int, reserved: Int): Int = end - reserved
                fun add(x: Int, y: Int): Int = x + y
            """.trimIndent())
            checkInvocation(ExitCode.OK, "", *args)
            val original = script.readText()
            assertTrue(original.isNotBlank())
            checkScript(target, script, listOf("λ😀", "7", "2147483647", "-2147483648"))
            file.writeText("class Item; fun cast(value: Any?) = value as Item; fun main() {}")
            checkInvocation(ExitCode.COMPILATION_ERROR, "Supply the Lua runtime KLIB", *args)
            file.writeText("fun main() { println(1L) }")
            checkInvocation(ExitCode.COMPILATION_ERROR, "Supply the Lua runtime KLIB", *args)
            assertEquals(original, script.readText())
            file.writeText("fun noEntry(): Int = 1")
            checkInvocation(ExitCode.COMPILATION_ERROR, "parameterless fun main()", *args)
            assertEquals(original, script.readText())
        }
    }

    @Test
    fun requiresRuntimeForCheckedProgressionSteps(@TempDir directory: File) {
        val source = directory.resolve("Step.kt")
        val script = directory.resolve("step.lua")
        for (step in listOf("0", "-1", "stride")) {
            source.writeText("""
                fun run(stride: Int) {
                    for (i in 3..1 step $step) println(i)
                }
                fun main() = run(2)
            """.trimIndent())
            checkInvocation(
                ExitCode.COMPILATION_ERROR, "Supply the Lua runtime KLIB", "-lua-target", "luau",
                "-libraries", ForTestCompileRuntime.stdlibCommonForTests().path,
                "-output", script.path, source.path,
            )
            assertTrue(!script.exists())
        }
    }

    @Test
    fun doesNotSpecializeUserDefinedUntil(@TempDir directory: File) {
        val source = directory.resolve("Custom.kt").apply {
            writeText("""
                fun main() {
                    for (i in 1 until 3) println(i)
                    println("done")
                }
                infix fun Int.until(end: Int): IntRange {
                    println("custom")
                    return end..this
                }
            """.trimIndent())
        }
        for (target in LuaTarget.entries) {
            val script = directory.resolve("$target.lua")
            val libraries = listOf(ForTestCompileRuntime.stdlibCommonForTests(), stdlibForTarget(target))
            checkInvocation(
                ExitCode.OK, "", "-lua-target", target.description,
                "-libraries", libraries.joinToString(File.pathSeparator), "-output", script.path, source.path,
            )
            checkScript(target, script, listOf("custom", "done"))
        }
    }

    @Test
    fun serializesRuntimeLibrary(@TempDir directory: File) {
        val library = directory.resolve("kotlin-lua-runtime.klib")
        checkInvocation(
            ExitCode.OK, "", "-lua-target", "5.1", "-Xallow-kotlin-package",
            "-libraries", ForTestCompileRuntime.stdlibCommonForTests().path,
            "-output", library.path, "libraries/stdlib/lua/runtime/varargs.kt",
        )
        ZipFile(library).use { archive ->
            val manifest = Properties()
            archive.getInputStream(archive.getEntry("default/manifest")).use { manifest.load(it) }
            assertEquals("LUA", manifest.getProperty("builtins_platform"))
            assertEquals("kotlin-lua-runtime", manifest.getProperty("unique_name"))
            assertTrue(archive.getEntry("default/linkdata/module").size > 0)
            assertTrue(archive.getEntry("default/ir/bodies.knb").size > 0)
        }
    }

    @Test
    fun allOpenPluginAcrossKlibs(@TempDir directory: File) {
        val metadata = ForTestCompileRuntime.stdlibCommonForTests()
        val plugin = ForTestCompileRuntime.allOpenCompilerPluginForTests()
        val library = directory.resolve("library.klib")
        val source = directory.resolve("Base.kt").apply {
            writeText("""
                package sample

                annotation class OpenMe
                @OpenMe class Base { fun answer() = "base" }
            """.trimIndent())
        }
        checkInvocation(
            ExitCode.OK, "", "-lua-target", "5.1", "-libraries", metadata.path, "-Xverify-ir=error",
            "-Xplugin=${plugin.path}", "-P", "plugin:org.jetbrains.kotlin.allopen:annotation=sample.OpenMe",
            "-output", library.path, source.path,
        )
        // Consumers see the transformed modality in the KLIB without loading the plugin again.
        val consumer = directory.resolve("Main.kt").apply {
            writeText("""
                import sample.Base

                class Child : Base() { override fun answer() = "OK" }
                fun display(value: Base) = println(value.answer())
                fun main() = display(Child())
            """.trimIndent())
        }
        for (target in LuaTarget.entries) {
            val script = directory.resolve("$target.lua")
            checkInvocation(
                ExitCode.OK, "", "-lua-target", target.description, "-Xverify-ir=error",
                "-libraries", listOf(metadata, library).joinToString(File.pathSeparator),
                "-output", script.path, consumer.path,
            )
            checkScript(target, script, listOf("OK"))
        }
    }

    @Test
    fun linkMainKlib(@TempDir directory: File) {
        val libraries = listOf(ForTestCompileRuntime.stdlibCommonForTests(), stdlibForTarget(LuaTarget.LUA_5_1))
        val paths = libraries.joinToString(File.pathSeparator)
        val source = directory.resolve("App.kt")
        val dependency = directory.resolve("library.klib")
        val main = directory.resolve("application.klib")
        source.writeText("package library\nfun answer() = 42\nfun main() = println(0)")
        checkInvocation(ExitCode.OK, "", "-lua-target", "5.1", "-libraries", paths, "-output", dependency.path, source.path)
        source.writeText("""
            private fun display(x: Int) = println(x)
            fun main() {
                val numbers = intArrayOf(library.answer())
                display(numbers[0])
                println(9007199254740993L)
            }
        """.trimIndent())
        val classpath = paths + File.pathSeparator + dependency.path
        checkInvocation(ExitCode.OK, "", "-lua-target", "5.1", "-libraries", classpath, "-output", main.path, source.path)
        assertTrue(source.delete())
        val original = main.readBytes()
        for (target in listOf(LuaTarget.LUA_5_1, LuaTarget.LUA_5_3)) {
            val output = directory.resolve("$target.lua")
            val options = if (target == LuaTarget.LUA_5_3) arrayOf("-Xlua-integer-width=64") else emptyArray()
            checkInvocation(
                ExitCode.OK, "", "-lua-target", target.description, "-libraries", classpath, "-Xinclude=${main.path}",
                "-Xverify-ir=error", *options, "-output", output.path,
            )
            assertEquals(target == LuaTarget.LUA_5_3, output.readText().startsWith("-- Kotlin/Lua integer-width=64"))
            checkScript(target, output, listOf("42", "9007199254740993"))
        }
        assertTrue(original.contentEquals(main.readBytes()))
    }

    @Test
    fun linkExportedKlib(@TempDir directory: File) {
        val libraries = listOf(ForTestCompileRuntime.stdlibCommonForTests(), stdlibForTarget(LuaTarget.LUAU))
        val args = arrayOf("-lua-target", "luau", "-libraries", libraries.joinToString(File.pathSeparator))
        val source = directory.resolve("Api.kt")
        val library = directory.resolve("api.klib")
        val script = directory.resolve("api.luau")
        source.writeText("import kotlin.lua.*\n@LuaExport fun vector(x: Any?) = x is LuauVector")
        checkInvocation(ExitCode.OK, "", *args, "-output", library.path, source.path)
        assertTrue(source.delete())
        checkInvocation(ExitCode.OK, "", *args, "-Xinclude=${library.path}", "-output", script.path)
        val runner = directory.resolve("run.luau")
        runner.writeText("""local api = require("./api")
            assert(api.vector(vector.create(1, 2, 3)) and not api.vector(false))
            print("OK")
        """)
        checkScript(LuaTarget.LUAU, runner, listOf("OK"))
    }

    @Test
    fun rejectInvalidLinkInputs(@TempDir directory: File) {
        val metadata = ForTestCompileRuntime.stdlibCommonForTests()
        val script = directory.resolve("bad.lua")
        val args = arrayOf("-lua-target", "5.1", "-libraries", metadata.path, "-Xinclude=${metadata.path}")
        checkInvocation(ExitCode.COMPILATION_ERROR, "requires a Lua script output", *args)
        checkInvocation(ExitCode.COMPILATION_ERROR, "requires a Lua script output", *args, "-output", "bad.klib")
        checkInvocation(ExitCode.COMPILATION_ERROR, "cannot be combined with -Xinclude", *args, "-output", script.path, "bad.kt")
        checkInvocation(ExitCode.COMPILATION_ERROR, "KLIB with IR", *args, "-output", script.path)
        checkInvocation(
            ExitCode.COMPILATION_ERROR, "Library not found", "-lua-target", "5.1", "-libraries", metadata.path,
            "-Xinclude=${directory.resolve("missing.klib")}", "-output", script.path,
        )
        assertFalse(script.exists())
    }

    @Test
    fun linksLuaLibraryAcrossDialects(@TempDir directory: File) {
        val metadata = ForTestCompileRuntime.stdlibCommonForTests()
        val source = directory.resolve("Seats.kt").apply {
            writeText("""
                package seats

                import kotlin.lua.toUtf8

                typealias Seats = Int
                fun records(s: dynamic): dynamic {
                    println("records")
                    return s.gmatch(s, "(%a)()(%d)".toUtf8())
                }
                fun report(s: dynamic) {
                    for ((letter, _, digit) in records(s)) {
                        println(letter)
                        println(digit)
                    }
                }
                fun printRanges() {
                    for (i in 1..2) println(i)
                    for (i in 2 downTo 1) println(i)
                    for (i in 1 until 2) println(i)
                    for (i in 2..<3) println(i)
                    for (i in (1..6 step 2).reversed()) println(i)
                }
                fun sum(vararg values: Int?): Int {
                    var result = 0
                    for ((i, v) in values.withIndex()) if (v != null) result += i + v
                    for (i in values.indices.reversed()) result += i
                    for (v in values) if (v != null) result += v
                    return result
                }
                fun unused(): Double = 1.5
                private fun reserved(): Int = 5
                fun seatsLeft(n: Seats): Seats = n - reserved()
                fun range(s: dynamic): dynamic = s.sub(s, *s.find(s, "bc".toUtf8()))
                fun mixed(s: dynamic): dynamic = s.format("%d:%d:%d".toUtf8(), *s.find(s, "bc".toUtf8()), 9)
            """.trimIndent())
        }
        val library = directory.resolve("seats.klib")
        checkInvocation(
            ExitCode.OK, "", "-lua-target", "luau", "-libraries", listOf(metadata, stdlibForTarget(LuaTarget.LUAU)).joinToString(File.pathSeparator),
            "-output", library.path, source.path,
        )
        val main = directory.resolve("Main.kt").apply {
            writeText("""
                import seats.*
                import kotlin.lua.toUtf8

                fun main() {
                    val count: Seats = seatsLeft(12)
                    println(count)
                    println(range("abcd".toUtf8()))
                    println(mixed("abcd".toUtf8()))
                    report("a1b2".toUtf8())
                    printRanges()
                    println(sum(1, null, 3))
                }
            """.trimIndent())
        }
        checkInvocation(
            ExitCode.COMPILATION_ERROR, "common standard library metadata", "-lua-target", "luau",
            "-libraries", library.path, main.path,
        )
        for (target in LuaTarget.entries) {
            val script = directory.resolve("$target.lua")
            checkInvocation(
                ExitCode.OK, "", "-lua-target", target.description,
                "-libraries", listOf(metadata, library, stdlibForTarget(target)).joinToString(File.pathSeparator),
                "-Xverify-ir=error", "-output", script.path, main.path,
            )
            checkScript(target, script, listOf("7", "bc", "2:3:9", "records", "a", "1", "b", "2", "1", "2", "2", "1", "1", "2", "5", "3", "1", "13"))
        }
    }

    @Test
    fun friendModuleVisibility(@TempDir directory: File) {
        val metadata = ForTestCompileRuntime.stdlibCommonForTests()
        val library = directory.resolve("library.klib")
        val source = directory.resolve("Library.kt").apply { writeText("internal fun answer() = 42") }
        checkInvocation(
            ExitCode.OK, "", "-lua-target", "luau", "-libraries", metadata.path,
            "-output", library.path, source.path,
        )

        val consumer = directory.resolve("Consumer.kt").apply { writeText("fun read() = answer()") }
        val args = arrayOf(
            "-lua-target", "luau", "-libraries", listOf(metadata, library).joinToString(File.pathSeparator),
            "-output", directory.resolve("consumer.klib").path, consumer.path,
        )
        checkInvocation(ExitCode.COMPILATION_ERROR, "internal", *args)
        checkInvocation(ExitCode.OK, "", "-Xfriend-modules=${library.path}", *args)
    }

    @Test
    fun linksTransitiveDependencies(@TempDir directory: File) {
        val metadata = ForTestCompileRuntime.stdlibCommonForTests()
        fun compile(name: String, source: String, vararg dependencies: File): File {
            val file = directory.resolve("$name.kt").apply { writeText(source) }
            val output = directory.resolve("$name.klib")
            checkInvocation(
                ExitCode.OK, "", "-lua-target", "luau", "-output", output.path,
                "-libraries", listOf(metadata, *dependencies).joinToString(File.pathSeparator), file.path,
            )
            return output
        }

        val seats = compile("seats", "package seats\nfun reserved(): Int = 5")
        val bridge = compile("bridge", "package bridge\nfun available(n: Int) = n - seats.reserved()", seats)
        val main = directory.resolve("Main.kt").apply { writeText("fun main() = println(bridge.available(12))") }
        val script = directory.resolve("main.lua")
        val args = arrayOf("-Xverify-ir=error", "-output", script.path, main.path)
        checkInvocation(
            ExitCode.COMPILATION_ERROR, "seats/reserved", "-lua-target", "luau",
            "-libraries", listOf(metadata, bridge).joinToString(File.pathSeparator), *args,
        )
        assertTrue(!script.exists())
        for (target in LuaTarget.entries) {
            checkInvocation(
                ExitCode.OK, "", "-lua-target", target.description,
                "-libraries", listOf(metadata, bridge, seats).joinToString(File.pathSeparator), *args,
            )
            checkScript(target, script, listOf("7"))
        }
    }

    @Test
    fun rejectsLuaLibraryWithoutIr(@TempDir directory: File) {
        val library = directory.resolve("broken.klib")
        library.resolve("default/manifest").apply {
            parentFile.mkdirs()
            writeText("unique_name=broken\nbuiltins_platform=LUA\n")
        }
        val source = directory.resolve("Main.kt").apply { writeText("fun main() = println(1)") }
        val libraries = listOf(ForTestCompileRuntime.stdlibCommonForTests(), library)
        checkInvocation(
            ExitCode.COMPILATION_ERROR, "KLIB has no IR", "-lua-target", "luau",
            "-libraries", libraries.joinToString(File.pathSeparator), source.path,
        )
    }

    @Test
    fun distributionLibraries(@TempDir directory: File) {
        val lib = directory.resolve("lib").apply { mkdirs() }
        ForTestCompileRuntime.stdlibCommonForTests().copyRecursively(lib.resolve("kotlin-stdlib-common.klib"))
        stdlibForTarget(LuaTarget.LUA_5_1).copyTo(lib.resolve("kotlin-stdlib-lua.klib"))
        stdlibForTarget(LuaTarget.LUAU).copyTo(lib.resolve("kotlin-stdlib-luau.klib"))
        val source = directory.resolve("Main.kt")
        val output = directory.resolve("main.lua")
        for (target in LuaTarget.entries) {
            val args = arrayOf("-kotlin-home", directory.path, "-lua-target", target.description, "-output", output.path, source.path)
            source.writeText("fun main() = println(arrayOf(42).copyOf()[0])")
            checkInvocation(ExitCode.OK, "", *args)
            assertEquals(target != LuaTarget.LUA_5_1, "table.move(" in output.readText(), target.description)
            checkScript(target, output, listOf("42"))
            source.writeText("fun pass(x: kotlin.lua.LuauBuffer) = x\nfun main() = println(42)")
            if (target == LuaTarget.LUAU) checkInvocation(ExitCode.OK, "", *args)
            else checkInvocation(ExitCode.COMPILATION_ERROR, "UNRESOLVED_REFERENCE", *args, "-Xrender-internal-diagnostic-names")
        }
    }

    @Test
    fun requiresCommonMetadata(@TempDir directory: File) {
        val file = directory.resolve("Seating.kt").apply { writeText("fun capacity(): Int = 12") }
        val args = arrayOf("-lua-target", "luau", file.path)
        checkInvocation(ExitCode.COMPILATION_ERROR, "common standard library metadata", *args, "-kotlin-home", directory.path)
        checkInvocation(ExitCode.COMPILATION_ERROR, "requires the light tree parser", *args, "-Xuse-fir-lt=false")
        checkInvocation(ExitCode.COMPILATION_ERROR, "Library not found", *args, "-libraries", directory.resolve("missing.klib").path)
        checkInvocation(
            ExitCode.COMPILATION_ERROR, "common metadata library", *args,
            "-libraries", ForTestCompileRuntime.stdlibJs().absolutePath,
        )
    }
}
