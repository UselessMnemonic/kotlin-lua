/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.gradle.tasks

import org.gradle.api.GradleException
import org.gradle.api.InvalidUserCodeException
import org.gradle.api.Project
import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.process.ExecOperations
import org.jetbrains.kotlin.compilerRunner.KotlinCompilerClass
import org.jetbrains.kotlin.compilerRunner.toArgumentStrings
import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dependencyResolutionTests.kotlinBuildDeps
import org.jetbrains.kotlin.gradle.dependencyResolutionTests.mavenCentralCacheRedirector
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.dsl.LuaTarget
import org.jetbrains.kotlin.gradle.dsl.multiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.COMPILER_CLASSPATH_CONFIGURATION_NAME
import org.jetbrains.kotlin.gradle.plugin.CreateCompilerArgumentsContext
import org.jetbrains.kotlin.gradle.plugin.KotlinCompilerArgumentsProducer.ArgumentType
import org.jetbrains.kotlin.gradle.plugin.diagnostics.KotlinToolingDiagnostics.KotlinTargetAlreadyDeclaredError
import org.jetbrains.kotlin.gradle.plugin.getKotlinPluginVersion
import org.jetbrains.kotlin.gradle.targets.lua.KotlinLuaBinary
import org.jetbrains.kotlin.gradle.targets.lua.KotlinLuaTarget
import org.jetbrains.kotlin.gradle.targets.lua.KotlinLuaTargetType
import org.jetbrains.kotlin.gradle.util.assertContainsDiagnostic
import org.jetbrains.kotlin.gradle.util.assertNoDiagnostics
import org.jetbrains.kotlin.gradle.util.buildProjectWithMPP
import org.jetbrains.kotlin.gradle.util.enableDefaultStdlibDependency
import org.jetbrains.kotlin.gradle.utils.newInstance
import java.io.ByteArrayOutputStream
import java.io.File
import javax.inject.Inject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

@OptIn(ExperimentalKotlinGradlePluginApi::class)
class LuaFrontendTest {
    private val KotlinLuaBinary.linkTask get() = linkTaskProvider.get() as KotlinLuaLink

    private fun Project.registerLuaTarget(name: String, type: KotlinLuaTargetType): KotlinLuaTarget {
        val target = when (type) {
            KotlinLuaTargetType.LUA -> multiplatformExtension.lua(name)
            KotlinLuaTargetType.LUAU -> multiplatformExtension.luau(name)
        }
        return target as KotlinLuaTarget
    }

    @Test
    fun luaDslUsesRegisteredKmpPresets() {
        val project = buildProjectWithMPP()
        val presets = project.multiplatformExtension.presetFunctions.presets
        for (type in KotlinLuaTargetType.values()) {
            val preset = presets.getByName(type.targetName)
            val target = project.registerLuaTarget("custom${type.name}", type)
            assertSame(preset, target.targetPreset)
            assertSame(target, project.registerLuaTarget(target.name, type))
        }
    }

    @Test
    fun duplicateTargetKindUsesStandardTargetDiagnostic() {
        for (type in KotlinLuaTargetType.values()) {
            val project = buildProjectWithMPP()
            project.registerLuaTarget("first", type)
            project.registerLuaTarget("second", type)
            project.evaluate()
            project.assertContainsDiagnostic(KotlinTargetAlreadyDeclaredError(type.targetName))
        }
    }

    @Test
    fun targetAndCompilationNamesHaveSeparateOutputDirectories() {
        val project = buildProjectWithMPP()
        val game = project.registerLuaTarget("game", KotlinLuaTargetType.LUAU)
        val gameTest = project.registerLuaTarget("gameTest", KotlinLuaTargetType.LUA)
        project.evaluate()
        project.assertNoDiagnostics(KotlinTargetAlreadyDeclaredError)

        val test = game.compilations.getByName("test").compileTaskProvider.get()
        val main = gameTest.compilations.getByName("main").compileTaskProvider.get()
        assertEquals(project.file("build/lua/game/test/${project.name}-test.klib"), test.outputFile.get().asFile)
        assertEquals(project.file("build/lua/gameTest/main/${project.name}.klib"), main.outputFile.get().asFile)
    }

    @Test
    fun customCompilationUsesKmpLifecycleAndDependencyInputs() {
        val project = buildProjectWithMPP(preApplyCode = { enableDefaultStdlibDependency(false) })
        val target = project.registerLuaTarget("game", KotlinLuaTargetType.LUAU)
        val compilation = target.compilations.create("integration")
        val compile = compilation.compileTaskProvider.get()
        assertSame(compilation.options, compile.compilerOptions)
        val library = project.file("fixture.klib")
        compilation.compileDependencyFiles = project.files(library)
        project.evaluate()

        assertEquals(setOf(library), compile.libraries.files)
        assertEquals(setOf(compile.outputFile.get().asFile), compilation.output.classesDirs.files)
        val lifecycle = project.tasks.getByName(compilation.compileAllTaskName)
        assertTrue(compile in lifecycle.taskDependencies.getDependencies(lifecycle))
    }

    @Test
    fun hierarchySelectorsUsePresetKindsForRenamedTargets() {
        val project = buildProjectWithMPP()
        val kotlin = project.multiplatformExtension
        kotlin.applyHierarchyTemplate {
            common {
                group("serverShared") {
                    withLua()
                    withJvm()
                }
                group("clientShared") {
                    withLuau()
                    withJvm()
                }
            }
        }
        kotlin.jvm()
        val server = kotlin.lua("server")
        val client = kotlin.luau("client")
        project.evaluate()

        for ((name, suffix) in listOf("main" to "Main", "test" to "Test")) {
            val serverGroup = kotlin.sourceSets.getByName("serverShared$suffix")
            val clientGroup = kotlin.sourceSets.getByName("clientShared$suffix")
            assertEquals(setOf(serverGroup), server.compilations.getByName(name).defaultSourceSet.dependsOn)
            assertEquals(setOf(clientGroup), client.compilations.getByName(name).defaultSourceSet.dependsOn)
        }
    }

    @Test
    fun sourceSetConventionsUseTheDefaultHierarchy() {
        val project = buildProjectWithMPP()
        project.multiplatformExtension.apply {
            val puc = lua()
            val game = luau()
            val sharedMain = sourceSets.luaCommonMain
            val sharedTest = sourceSets.luaCommonTest
            assertSame(puc.compilations.getByName("main").defaultSourceSet, sourceSets.luaMain.get())
            assertSame(puc.compilations.getByName("test").defaultSourceSet, sourceSets.luaTest.get())
            assertSame(game.compilations.getByName("main").defaultSourceSet, sourceSets.luauMain.get())
            assertSame(game.compilations.getByName("test").defaultSourceSet, sourceSets.luauTest.get())

            project.evaluate()
            for (leaf in listOf(sourceSets.luaMain, sourceSets.luauMain)) {
                assertTrue(sharedMain.get() in leaf.get().dependsOn)
            }
            for (leaf in listOf(sourceSets.luaTest, sourceSets.luauTest)) {
                assertTrue(sharedTest.get() in leaf.get().dependsOn)
            }
        }
    }

    @Test
    fun singleTargetHierarchy() {
        val project = buildProjectWithMPP(preApplyCode = { enableDefaultStdlibDependency(false) })
        val target = project.registerLuaTarget("game", KotlinLuaTargetType.LUAU)
        assertSame(target, project.registerLuaTarget("game", KotlinLuaTargetType.LUAU))
        assertFailsWith<InvalidUserCodeException> {
            project.registerLuaTarget("game", KotlinLuaTargetType.LUA)
        }
        project.evaluate()
        val main = target.compilations.getByName("main")
        val test = target.compilations.getByName("test")
        assertEquals(setOf("commonMain", "luaCommonMain", "gameMain"), main.allKotlinSourceSets.map { it.name }.toSet())
        assertEquals(setOf("commonTest", "luaCommonTest", "gameTest"), test.allKotlinSourceSets.map { it.name }.toSet())
        assertTrue(main in test.associatedCompilations)
        val compile = main.compileTaskProvider.get()
        val testCompile = test.compileTaskProvider.get()
        val mainKlib = compile.outputFile.get().asFile.absolutePath
        val dependencies = CreateCompilerArgumentsContext(setOf(ArgumentType.DependencyClasspath))
        assertEquals(null, compile.createCompilerArguments(dependencies).friendModules)
        val args = testCompile.createCompilerArguments(dependencies)
        assertEquals(mainKlib, args.libraries)
        assertEquals(mainKlib, args.friendModules)
        assertTrue(target.publishable)
    }

    @Test
    fun namedBinariesShareOnlyTheirTargetCompilation() {
        val project = buildProjectWithMPP()
        val kotlin = project.extensions.getByType(KotlinMultiplatformExtension::class.java)
        val lua = kotlin.lua()
        val luau = kotlin.luau()
        val legacy = lua.binaries.executable("legacy")
        val modern = lua.binaries.executable("modern") { compilerOptions.luaTarget.set(LuaTarget.LUA_5_3) }
        val game = luau.binaries.executable("modern")
        assertFailsWith<InvalidUserCodeException> { lua.binaries.executable("game") { compilerOptions.luaTarget.set(LuaTarget.LUAU) } }
        assertFailsWith<InvalidUserCodeException> { luau.binaries.executable("legacy") { compilerOptions.luaTarget.set(LuaTarget.LUA_5_1) } }
        assertFailsWith<InvalidUserCodeException> { lua.binaries.executable("../other") }
        project.evaluate()

        val entry = project.file("build/lua/lua/main/${project.name}.klib")
        assertEquals(entry, legacy.linkTask.entryModule.get().asFile)
        assertEquals(entry, modern.linkTask.entryModule.get().asFile)
        assertEquals(project.file("build/lua/luau/main/${project.name}.klib"), game.linkTask.entryModule.get().asFile)
        assertEquals(project.file("build/bin/lua/modern/modern.lua"), modern.linkTask.outputFile.get().asFile)
        assertEquals(project.file("build/bin/luau/modern/modern.lua"), game.linkTask.outputFile.get().asFile)
        val main = lua.compilations.getByName("main")
        assertEquals(setOf("commonMain", "luaCommonMain", "luaMain"), main.allKotlinSourceSets.map { it.name }.toSet())
        assertTrue(main.compileTaskProvider.get() in modern.linkTask.taskDependencies.getDependencies(modern.linkTask))
    }

    @Test
    fun defaultStdlibFollowsTargetKind() {
        val project = buildProjectWithMPP()
        project.repositories.kotlinBuildDeps()
        val targets = KotlinLuaTargetType.values().associateWith { type ->
            project.registerLuaTarget("custom${type.name}", type)
        }
        val links = targets.mapValues { (_, target) -> target.binaries.executable("app") }
        project.evaluate()

        for ((type, target) in targets) {
            val main = target.compilations.getByName("main")
            val compile = main.compileTaskProvider.get()
            val files = compile.libraries.files
            assertEquals(2, files.size)
            val module = "kotlin-stdlib-${type.targetName}"
            assertTrue(files.all { it.name.startsWith("$module-") && it.extension == "klib" })
            assertEquals(1, files.count { it.name.endsWith("-metadata.klib") })
            assertEquals(files, links.getValue(type).linkTask.libraries.files)
            val classpath = project.configurations.getByName(main.compileDependencyConfigurationName)
            val modules = classpath.incoming.resolutionResult.allComponents.map { it.id }.filterIsInstance<ModuleComponentIdentifier>()
            assertEquals(setOf(project.getKotlinPluginVersion()), modules.map { it.version }.toSet())
        }
    }

    private val errorPattern = Regex("""(?:.*: )?error: (.+)""")

    abstract class Services {
        @get:Inject
        abstract val execOperations: ExecOperations
    }

    @Test
    fun compileMultiplatformSources() {
        // This fixture builds the stdlib from source and supplies those exact KLIBs to each consumer.
        fun projectWithLocalStdlib() = buildProjectWithMPP(preApplyCode = { enableDefaultStdlibDependency(false) })

        val project = projectWithLocalStdlib()
        project.repositories.kotlinBuildDeps()
        project.repositories.mavenCentralCacheRedirector()
        val compiler = project.configurations.getByName(COMPILER_CLASSPATH_CONFIGURATION_NAME)
        val compilerId = compiler.incoming.resolutionResult.allComponents.map { it.id }
            .filterIsInstance<ModuleComponentIdentifier>()
            .single { it.group == "org.jetbrains.kotlin" && it.module == "kotlin-compiler-embeddable" }
        assertEquals(project.getKotlinPluginVersion(), compilerId.version)

        val sourceSets = project.extensions.getByType(KotlinMultiplatformExtension::class.java).sourceSets
        val common = sourceSets.getByName("commonMain")

        fun source(name: String, text: String) {
            val file = project.file("src/$name/kotlin/Seats.kt")
            file.parentFile.mkdirs()
            file.writeText(text)
        }

        source(
            common.name,
            """
                typealias SeatCount = Int
                fun total(n: Int): Int {
                    var sum = 0
                    for (i in (1..n step 2).reversed()) sum += i
                    return sum
                }
                fun firstReserved(n: Int): Int {
                    val seats = Array(4) { index ->
                        if (index == n) return index
                        index + 1
                    }
                    return seats.size
                }
                fun sumSeats(values: Array<Int>): Int {
                    var sum = 0
                    values.forEach { sum += it }
                    return sum
                }
                expect fun reservationCount(): Int
            """.trimIndent(),
        )
        val exec = project.objects.newInstance<Services>().execOperations
        val metadata = project.files(requireNotNull(System.getProperty("luaCommonMetadata")))
        val luaSources = generateSequence(File("").absoluteFile) { it.parentFile }
            .map { it.resolve("libraries/stdlib/lua") }.first { it.isDirectory }

        val library = projectWithLocalStdlib()
        library.repositories.kotlinBuildDeps()
        library.repositories.mavenCentralCacheRedirector()
        val stdlibTargets = KotlinLuaTargetType.values().associateWith { type ->
            library.registerLuaTarget(type.targetName, type).also { target ->
                target.compilations.getByName("main").defaultSourceSet.dependencies { implementation(library.files(metadata)) }
            }
        }
        library.evaluate()
        val stdlibSources = library.extensions.getByType(KotlinMultiplatformExtension::class.java).sourceSets
        val (commonByDirectory, platform) = luaSources.resolve("sharedSources.txt").readLines()
            .partition { it.startsWith("src/") || it.startsWith("common/src/") || it.startsWith("lua/common/") }
        val commonSources = commonByDirectory + luaSources.resolve("additionalCommonSources.txt").readLines()
        stdlibSources.getByName("commonMain").kotlin.srcDir(luaSources.parentFile).include(commonSources)
        val sharedSources = stdlibSources.getByName("luaCommonMain").kotlin
        for (dir in listOf("builtins", "runtime", "generated")) sharedSources.srcDir(luaSources.resolve(dir))
        val sharedPlatform = library.objects.sourceDirectorySet("shared", "Shared Lua stdlib sources")
        sharedPlatform.srcDir(luaSources.parentFile).include(platform)
        sharedSources.source(sharedPlatform)
        stdlibSources.getByName("luaMain").kotlin.srcDir(luaSources.resolve("puc"))
        stdlibSources.getByName("luauMain").kotlin.srcDir(luaSources.resolve("luau"))
        val stdlibs = stdlibTargets.mapValues { (type, target) ->
            val task = target.compilations.getByName("main").compileTaskProvider.get()
            task.compilerOptions.freeCompilerArgs.addAll(
                "-Xallow-kotlin-package", "-Xexpect-actual-classes", "-Xstdlib-compilation",
                "-Xcompanion-blocks", "-Xcollection-literals",
                "-opt-in=kotlin.contracts.ExperimentalContracts", "-opt-in=kotlin.ExperimentalMultiplatform", "-Xdont-warn-on-error-suppression"
            )
            task.outputFileName.set("kotlin-stdlib-${type.targetName}.klib")
            task.compileWithCli()
            task.outputFile
        }

        val app = projectWithLocalStdlib()
        app.repositories.kotlinBuildDeps()
        app.repositories.mavenCentralCacheRedirector()
        val appLibraries = app.files(metadata, stdlibs.getValue(KotlinLuaTargetType.LUA))
        val lua = app.registerLuaTarget("lua", KotlinLuaTargetType.LUA)
        lua.compilations.getByName("main").defaultSourceSet.dependencies { implementation(appLibraries) }
        val legacy = lua.binaries.executable("legacy")
        val modern = lua.binaries.executable("modern") {
            compilerOptions {
                luaTarget.set(LuaTarget.LUA_5_3)
                freeCompilerArgs.add("-Xlua-integer-width=64")
            }
        }
        app.evaluate()
        // Link the same coroutine KLIB twice after removing the Kotlin sources.
        val files = listOf(
            "commonMain" to """
                import kotlin.coroutines.*

                internal lateinit var pending: Continuation<Int>
                suspend fun answer(): Int {
                    val value = suspendCoroutine<Int> { pending = it }
                    return value + 1
                }
            """.trimIndent(),
            "luaMain" to """
                import kotlin.coroutines.*

                fun main() {
                    var result = 0
                    val block: suspend () -> Int = { answer() }
                    block.startCoroutine(Continuation(EmptyCoroutineContext) { result = it.getOrThrow() })
                    check(result == 0)
                    pending.resume(41)
                    println(result)
                }
            """.trimIndent(),
        ).map { (name, body) ->
            app.file("src/$name/kotlin/App.kt").apply {
                parentFile.mkdirs()
                writeText(body)
            }
        }
        val compile = lua.compilations.getByName("main").compileTaskProvider.get()
        compile.compileWithCli()
        files.forEach { assertTrue(it.delete()) }
        app.file("src/commonTest/kotlin/Test.kt").apply {
            parentFile.mkdirs()
            writeText("fun resumePending() = pending")
        }
        val testCompile = lua.compilations.getByName("test").compileTaskProvider.get()
        testCompile.compileWithCli()
        assertTrue(testCompile.outputFile.get().asFile.isFile)
        for ((task, version) in listOf(legacy.linkTask to "5.1", modern.linkTask to "5.3")) {
            val args = task.createCompilerArguments()
            assertEquals(compile.outputFile.get().asFile.absolutePath, args.includes)
            assertEquals(version, args.luaTarget)
            assertEquals(if (version == "5.3") listOf("-Xlua-integer-width=64") else emptyList(), args.freeArgs)
            assertEquals(appLibraries.files, task.libraries.files)
            task.compileWithCli()
            val output = task.outputFile.get().asFile
            assertEquals(version == "5.3", output.readText().startsWith("-- Kotlin/Lua integer-width=64"))
            System.getProperty("lua.test.lua$version")?.let { interpreter ->
                val stdout = ByteArrayOutputStream()
                exec.exec {
                    it.commandLine(interpreter, output.absolutePath)
                    it.standardOutput = stdout
                }
                assertEquals("42", stdout.toString().trim())
            }
        }

        val producer = projectWithLocalStdlib()
        producer.repositories.kotlinBuildDeps()
        producer.repositories.mavenCentralCacheRedirector()
        val producerLibraries = producer.files(metadata, stdlibs.getValue(KotlinLuaTargetType.LUAU))
        val libraryTarget = producer.registerLuaTarget("library", KotlinLuaTargetType.LUAU)
        libraryTarget.compilations.getByName("main").defaultSourceSet.dependencies { implementation(producerLibraries) }
        producer.evaluate()
        producer.file("src/commonMain/kotlin/Labels.kt").apply {
            parentFile.mkdirs()
            writeText("""
                package reservations
                fun labelCode(text: CharSequence, index: Int) = text.subSequence(index, index + 1)[0].code
            """.trimIndent())
        }
        producer.file("src/libraryMain/kotlin/Reservations.kt").apply {
            parentFile.mkdirs()
            writeText("""
                package reservations
                external object math {
                    @kotlin.lua.LuaStatic fun abs(value: Int): Int
                }
                external fun tonumber(text: kotlin.lua.LuaString, base: Int = kotlin.lua.definedExternally): Int?
                @kotlin.lua.LuaModule("./pricing")
                @kotlin.lua.LuaQualifier("Voucher")
                external interface Voucher {
                    val amount: Int
                    companion object { operator fun invoke(amount: Int): Voucher }
                }
                external interface NativeGroup {
                    operator fun plus(other: NativeGroup): NativeGroup
                }
                external interface Text {
                    fun sub(first: Int, last: Int): kotlin.lua.LuaString
                }
                @Suppress("UNCHECKED_CAST_TO_EXTERNAL_INTERFACE")
                fun text(value: Any) = value as Text
                fun absolute() = math::abs
                fun asTable(value: Any) = value as kotlin.lua.LuaTable

                interface Counter {
                    fun next(): Int
                }

                open class Readiness : (Tickets) -> Boolean {
                    override fun invoke(tickets: Tickets) = false
                }
                fun nativeCallback(value: Any) = value as? kotlin.lua.LuaFunction
                fun acceptsCallback(value: Any) = value is Function2<*, *, *>
                fun readiness(tickets: Tickets) = tickets::ready
                fun callableName(value: kotlin.reflect.KCallable<*>) = value.name
                fun isReference(value: Any?) = value is kotlin.reflect.KFunction<*>
                fun prefixReference(tickets: Tickets) = tickets::prefix
                fun unboundPrefix() = Tickets::prefix
                class Tickets(val first: Int) {
                    inner class Batch(val size: Int) {
                        fun end() = first + size
                    }

                    fun counter(): Counter {
                        var current = first
                        return object : Counter {
                            override fun next() = current++
                        }
                    }

                    val label by Label()
                    lateinit var prefix: String
                    fun ready() = ::prefix.isInitialized
                    fun reader(): () -> String {
                        val suffix by Label()
                        return { prefix + suffix }
                    }
                }

                class Label {
                    operator fun getValue(owner: Any?, property: kotlin.reflect.KProperty<*>) = property.name
                }
                @kotlin.lua.LuaExport
                open class Reservation(@kotlin.lua.LuaName("reserved") val count: Int) {
                    companion object { val defaultCount = 5 }
                    @kotlin.lua.LuaName("free")
                    open fun remaining(capacity: Int = count + 10) = capacity - count
                }
                fun available(r: Any?) = if (r is Reservation) r.remaining(15) else 0
                fun seats(vararg values: Int?): Int = values.size
                fun seatLabel(): String = "\u0000\uD83D\uDE00\uD800"
                fun seatSection(text: CharSequence) = text.substring(1, text.lastIndex)
                fun occupied(size: Int) = BooleanArray(size) { it == 1 }
                fun generate(n: Int, init: (Int) -> Int): Array<Int> = Array(n, init)
                fun <T, R> T.convert(action: T.() -> R): R = action()
                inline fun <T, R> T.mapSeat(action: (T) -> R): R = action(this)
                fun adder(n: Int): (Int) -> Int = { it + n }
                fun adjust(n: Int, f: (Int) -> Int): Int = f(n)
                @kotlin.lua.LuaExport fun reserved(): Int = Reservation.defaultCount
                fun divide(a: Int, b: Int) = a / b
                fun identifiers(base: Long): LongArray = LongArray(3) { base + it }
                fun identifier(text: String): Long = text.toLongOrNull() ?: Long.MIN_VALUE
                fun unsignedRatio(value: ULong) = value / 3uL
                @OptIn(ExperimentalUnsignedTypes::class)
                fun word(value: UInt): UInt = uintArrayOf(value)[0] / 3u
                sealed interface Booking {
                    data object Pending : Booking
                    enum class Decision : Booking {
                        APPROVED { override fun accepted() = true },
                        DECLINED;
                        open fun accepted() = false
                    }
                }
                fun pending(): Booking = Booking.Pending
                data class Seat(val row: Int, val label: String)
                class Ticket(val number: Int) {
                    override fun equals(other: Any?) = other is Ticket && number == other.number
                    override fun hashCode() = number
                    override fun toString() = "ticket=${'$'}number"
                }
                fun parseWord(text: String): UInt = text.toUInt(16)
                fun isMaximum(value: dynamic): Boolean = value == UInt.MAX_VALUE && value != 4294967295.0
                fun fromNative(value: dynamic): UInt = value
                fun advance(start: dynamic): dynamic {
                    var current: dynamic = start
                    current += 2
                    return current++
                }
                fun sequence(end: UInt): UIntProgression = (end - 4u..end step 2).reversed()
                fun ratio(a: Long, b: Long) = a / b
                fun record(t: dynamic, n: Int) {
                    try {
                        throw t
                    } catch (e: dynamic) {
                        e[0] = n
                    } finally {
                        t.count = t[0]
                    }
                }
            """.trimIndent())
        }
        producer.file("src/libraryMain/kotlin/Pricing.kt").writeText("""
            @file:kotlin.lua.LuaModule("./pricing")
            @file:kotlin.lua.LuaQualifier("rates")
            package reservations

            @kotlin.lua.LuaName("per-seat") external fun price(seats: Int): Int
        """.trimIndent())
        producer.file("src/libraryMain/kotlin/Inventory.kt").writeText("""
            package reservations

            object InventoryLog { var starts = 0 }
            private val registration = register()
            private fun register(): Int = ++InventoryLog.starts
            var remainingSeats = 7
            val inventoryName by Label()
            fun stock() = remainingSeats
            fun stockReference() = ::remainingSeats
        """.trimIndent())
        val libraryTask = libraryTarget.compilations.getByName("main").compileTaskProvider.get()
        libraryTask.outputFileName.set("reservations.klib")
        libraryTask.compileWithCli()
        val targets = KotlinLuaTargetType.values().associateWith { type ->
            project.registerLuaTarget(type.targetName, type).also { target ->
                target.compilations.getByName("main").defaultSourceSet.dependencies {
                    implementation(project.files(stdlibs.getValue(type)))
                }
            }
        }
        common.dependencies { implementation(project.files(metadata)) }
        project.evaluate()
        val shared = sourceSets.getByName("luaCommonMain")
        shared.dependencies { implementation(project.files(libraryTask.outputFile)) }
        assertTrue(common in shared.dependsOn)
        source(
            shared.name,
            """
                fun seatsLeft(capacity: SeatCount): SeatCount {
                    var remaining = capacity
                    var reserved = reservationCount()
                    while (reserved > 0) {
                        if (remaining == 0) break
                        remaining -= 1
                        reserved -= 1
                    }
                    return if (remaining > 0 && remaining <= capacity) remaining else 0
                }
            """.trimIndent(),
        )
        for ((target, kotlinTarget) in targets) {
            val name = target.targetName
            val test = kotlinTarget.compilations.getByName("test")
            assertEquals(setOf("commonTest", "luaCommonTest", "${name}Test"), test.allKotlinSourceSets.map { it.name }.toSet())
            val compilation = kotlinTarget.compilations.getByName("main")
            val leaf = compilation.defaultSourceSet
            assertEquals("${name}Main", leaf.name)
            assertTrue(shared in leaf.dependsOn)
            val task = compilation.compileTaskProvider.get()
            // Exercise direct script compilation independently of the KLIB/link pipeline.
            task.outputFileName.set("main.lua")
            task.exclude("**/Ignored.kt")
            project.file("src/${leaf.name}/kotlin/Ignored.kt").apply {
                parentFile.mkdirs()
                writeText("invalid Kotlin")
            }
            assertFalse(task.createCompilerArguments().fragmentSources.any { it.endsWith("Ignored.kt") })
            task.compilerOptions.freeCompilerArgs.addAll("-Xrender-internal-diagnostic-names", "-Xverify-ir=error", "-Xlua-enable-array-range-checks")
            task.compilerOptions.freeCompilerArgs.add("-Xinteger-division-check")
            val script = task.outputFile.get().asFile
            assertEquals(project.file("build/lua/$name/main/main.lua"), script)
            assertEquals(setOf("commonMain", "luaCommonMain", leaf.name), task.createCompilerArguments().fragments.toSet())

            source(leaf.name, "actual fun reservationCount(): String = \"two\"")
            val failure = assertFailsWith<GradleException> { task.compileWithCli() }
            val error = failure.message!!.lineSequence().mapNotNull { errorPattern.matchEntire(it)?.groupValues?.get(1) }.single()
            assertEquals("[EXPECT_ACTUAL_INCOMPATIBLE_RETURN_TYPE]", error.substringBefore(' '))
            assertFalse(script.exists())

            val tool = if (target == KotlinLuaTargetType.LUAU) "luau" else "lua${target.defaultCompilerTarget.target}"
            fun checkLibrary(declarations: String, consumer: String) {
                source(leaf.name, declarations.trimIndent())
                task.compileWithCli()
                System.getProperty("lua.test.$tool")?.let { interpreter ->
                    script.resolveSibling("pricing.lua").writeText("""
                        local Voucher = setmetatable({}, {
                            __call = function(self, amount) return {amount = amount} end
                        })
                        return {Voucher = Voucher, rates = {["per-seat"] = function(n) return n * 3 end}}
                    """.trimIndent())
                    val runner = script.resolveSibling("consumer.lua")
                    runner.writeText("local api = require(\"./main\")\n" + consumer.trimIndent())
                    exec.exec {
                        it.workingDir(script.parentFile)
                        it.commandLine(interpreter, runner.absolutePath)
                    }
                }
            }

            checkLibrary(
                """
                    import kotlin.lua.LuaExport
                    actual fun reservationCount(): Int = 0
                    @LuaExport fun labelLength() = reservations.seatLabel().length
                    @LuaExport fun section() = reservations.seatSection(reservations.seatLabel()) == "😀"
                    @LuaExport fun search() = reservations.seatLabel().indexOf("😀", ignoreCase = true)
                    @LuaExport fun booked(index: Int) = reservations.occupied(3)[index]
                    @LuaExport fun code(index: Int) = reservations.labelCode(reservations.seatLabel(), index)
                    @LuaExport fun erased(value: Int): Any = value.toChar()
                    @LuaExport fun read(value: Any) = (value as Char).code
                """,
                """
                    assert(api.labelLength() == 4)
                    assert(api.section())
                    assert(api.search() == 1)
                    assert(api.booked(0) == false and api.booked(1) == true)
                    assert(api.code(0) == 0 and api.code(3) == 0xD800)
                    assert(api.code(1) == 0xD83D and api.code(2) == 0xDE00)
                    assert(api.read(api.erased(0xD800)) == 0xD800)
                """,
            )
            if (target == KotlinLuaTargetType.LUAU) {
                checkLibrary(
                    """
                        import kotlin.lua.*
                        actual fun reservationCount(): Int = 0
                        @LuaExport fun vector(x: Any?) = x as? LuauVector
                        @LuaExport fun bytes(x: Any?) = x as? LuauBuffer
                    """,
                    """
                        local v, b = vector.create(1, 2, 3), buffer.create(4)
                        assert(api.vector(v).z == 3 and rawequal(api.bytes(b), b))
                        assert(api.vector(b) == nil and api.bytes(v) == nil)
                    """,
                )
            }
            checkLibrary(
                """
                    @file:kotlin.lua.LuaExport
                    import kotlin.lua.*

                    @LuaExport.Ignore actual fun reservationCount(): Int = reservations.reserved()
                    @LuaName("available") fun remaining(capacity: SeatCount = 12) = seatsLeft(capacity)
                    fun voucherTotal(n: Int) = reservations.Voucher(reservations.price(n)).amount
                    fun combine(left: reservations.NativeGroup, right: reservations.NativeGroup) = left + right
                    enum class Size(val seats: Int) { SMALL(2), LARGE(8) }
                    class Group(n: SeatCount = reservationCount()) : reservations.Reservation(n) {
                        @LuaName("ofSize") constructor(size: Size) : this(size.seats)
                        operator fun plus(other: Group) = Group(count + other.count)
                        operator fun compareTo(other: Group) = count - other.count
                        override fun remaining(capacity: Int) = super.remaining(capacity) - 2
                        companion object {
                            @LuaStatic var capacity = 12
                            @LuaStatic fun create() = Group()
                        }
                    }
                    object BookingDesk { fun group() = Group.Companion.create() }
                """,
                """
                    assert(api.voucherTotal(4) == 12)
                    assert(api.available() == 7 and api.available(9) == 4)
                    assert(api.reserved == nil and api.seatsLeft == nil and api.reservationCount == nil)
                    assert(api.Reservation == nil)
                    assert(rawget(api.Group, "Companion") == nil)
                    api.Group.setCapacity(18)
                    assert(rawget(api.Group, "Companion").capacity == 18)
                    api.Group.Companion.capacity = 20
                    assert(api.Group.getCapacity() == 20 and api.Group.create():free() == 8)
                    local g = api.Group()
                    local small = api.Group.ofSize(api.Size.SMALL)
                    assert(small < g and (small + g).reserved == 7)
                    local combined = api.combine(small, g)
                    assert(rawequal(getmetatable(combined), api.Group) and combined.reserved == 7)
                    local foreign = setmetatable({}, {__add = function(a, b) return b end})
                    assert(rawequal(api.combine(foreign, g), g))
                    assert(api.Size.SMALL < api.Size.LARGE and api.Size.LARGE.seats == 8)
                    assert(rawequal(getmetatable(g), api.Group))
                    assert(g.reserved == 5 and g:free() == 8 and g:free(20) == 13)
                    assert(api.Group.Companion:create():free() == 8)
                    assert(api.BookingDesk:group().reserved == 5)
                """,
            )
            checkLibrary(
                """
                    import kotlin.lua.*

                    actual fun reservationCount(): Int = reservations.reserved()
                    @LuaExport.Default @LuaOverloads
                    fun available(capacity: SeatCount = 12, held: Int) = seatsLeft(capacity) - held
                """,
                """
                    assert(type(api) == "function")
                    assert(api(2) == 5 and api(9, 1) == 3)
                """,
            )

            // Link the numeric consumer separately to stay within the Lua 5.1 chunk local limit.
            checkLibrary(
                """
                    import kotlin.lua.LuaExport

                    actual fun reservationCount(): Int = reservations.reserved()
                    @LuaExport fun verifyIdentifiers() = checkIdentifiers(IntArray(4) { it * it })
                    fun checkIdentifiers(squares: IntArray) {
                        val ids = reservations.identifiers(9007199254740992L)
                        check(ids[1] == 9007199254740993L)
                        check(reservations.identifier(ids[1].toString()) == ids[1])
                        check(reservations.identifier("invalid") == Long.MIN_VALUE)
                        check(reservations.unsignedRatio(ULong.MAX_VALUE) == 6148914691236517205uL)
                        check(reservations.word(UInt.MAX_VALUE) == 1431655765u)
                        val seat = reservations.Seat(4, "A")
                        check(seat == reservations.Seat(4, "A"))
                        val (row, label) = seat
                        check(row == 4 && label == "A")
                        check(seat.copy(row = 5) == reservations.Seat(5, "A"))
                        check(seat.copy() !== seat)
                        check(seat.hashCode() == 4 * 31 + 65)
                        check(seat.toString() == "Seat(row=4, label=A)")
                        val ticket: Any = reservations.Ticket(7)
                        check(ticket == reservations.Ticket(7))
                        check(ticket.hashCode() == 7)
                        check(ticket.toString() == "ticket=7")
                        val end = reservations.parseWord("ffffffff")
                        check(end == UInt.MAX_VALUE)
                        check(reservations.isMaximum(end))
                        check(reservations.fromNative(end).toInt() == -1)
                        check(reservations.advance(4) == 6)
                        var wordCount = 0
                        for (value in reservations.sequence(end)) {
                            check(value == end - 2u * wordCount.toUInt())
                            wordCount++
                        }
                        check(wordCount == 3)
                        check(ids[1] - ids[0] == 1L)
                        check(reservations.ratio(ids[2], 2L) == 4503599627370497L)
                        val checkedLong = try {
                            reservations.ratio(ids[0], squares[0].toLong())
                        } catch (e: ArithmeticException) {
                            -1L
                        }
                        check(checkedLong == -1L)
                    }
                """,
                "api.verifyIdentifiers()",
            )

            // Keep the delegated property and its references in a separate Lua 5.1 chunk as well.
            checkLibrary(
                """
                    import kotlin.lua.LuaExport
                    import reservations.remainingSeats
                    import reservations.inventoryName

                    actual fun reservationCount(): Int = reservations.reserved()
                    @LuaExport fun recordSeats(t: dynamic, capacity: Int, key: Int, offset: Int) {
                        reservations.record(t, seatsLeft(capacity))
                        t[key + offset] = t.count
                        t.recordedSeats = t.count
                    }
                    @LuaExport fun checkInventory() {
                        val stock = ::remainingSeats
                        val label = ::inventoryName
                        check(stock.name == "remainingSeats" && label.name == "inventoryName")
                        check(reservations.InventoryLog.starts == 0)
                        reservations.remainingSeats = 5
                        check(reservations.InventoryLog.starts == 1)
                        check(reservations.remainingSeats == 5 && reservations.stock() == 5)
                        check(reservations.inventoryName == "inventoryName" && label.get() == "inventoryName")
                        stock.set(6)
                        check(reservations.stockReference()() == 6)
                        check(reservations.InventoryLog.starts == 1)
                    }
                """,
                """
                    api.checkInventory()
                    local t = {}
                    api.recordSeats(t, 12, -1, 0)
                    assert(t[0] == 7 and t[-1] == 7 and t.recordedSeats == 7)
                """,
            )

            source(
                leaf.name,
                """
                    import kotlin.lua.toUtf8
                    import reservations.Booking
                    import reservations.Booking.Decision
                    import reservations.convert
                    import reservations.mapSeat

                    actual fun reservationCount(): Int = reservations.reserved()
                    class Group : reservations.Reservation(reservationCount()) {
                        override fun remaining(capacity: Int) = super.remaining(capacity) - 2
                    }
                    fun checked(value: Any?): Int = try {
                        (value as reservations.Reservation).count
                    } catch (e: RuntimeException) {
                        -1
                    }
                    fun remaining(n: Int): Int = 1 + n.mapSeat { if (it < 0) return 0 else it }
                    fun status(booking: Booking): Int = when (booking) {
                        Booking.Pending -> 0
                        is Decision -> if (booking.accepted()) 1 else -1
                    }
                    class IsReady : reservations.Readiness() {
                        override fun invoke(tickets: reservations.Tickets) = tickets.ready()
                    }
                    fun checkExternalBindings() {
                        check(reservations.math.abs(-2) == 2 && reservations.absolute()(-7) == 7)
                        check(reservations.tonumber("42".toUtf8()) == 42 && reservations.tonumber("11".toUtf8(), 2) == 3)
                        check(reservations.text("abcd".toUtf8()).sub(2, 3) == "bc".toUtf8())
                        val table = reservations.asTable(reservations.Tickets(1))
                        table[-1] = 17
                        check(table[-1] == 17)
                    }
                    fun checkCallableMetadata() {
                        val tickets = reservations.Tickets(2)
                        val ready = reservations.readiness(tickets)
                        val callback: (reservations.Tickets) -> Boolean = IsReady()
                        check(reservations.acceptsCallback(callback) && !reservations.isReference(callback))
                        check(ready.name == "ready" && !ready() && !callback(tickets))
                        check(reservations.isReference(ready))
                        check(reservations.nativeCallback(ready) == null)
                        val native = reservations.nativeCallback { tickets.ready() }
                        check(native != null && !native())
                        check(ready == tickets::ready && ready.hashCode() == (tickets::ready).hashCode())
                        check(reservations.callableName(reservations.Tickets::ready) == "ready")
                        val property: Any = reservations.prefixReference(tickets)
                        check(property is kotlin.reflect.KMutableProperty0<*>)
                        check(property == tickets::prefix)
                        check(!reservations.isReference(property))
                        check(reservations.callableName(property) == "prefix")
                        tickets.prefix = "assigned"
                        check(ready() && callback(tickets) && native())
                    }
                    fun checkPropertyReferences() {
                        val tickets = reservations.Tickets(1)
                        val bound = reservations.prefixReference(tickets)
                        val unbound = reservations.unboundPrefix()
                        check(bound.name == "prefix" && !tickets.ready())
                        unbound.set(tickets, "A")
                        check(bound.get() == "A" && (tickets::prefix)() == "A")
                        bound.set("B")
                        check(unbound(tickets) == "B" && reservations.Tickets::prefix.get(tickets) == "B")
                    }
                    fun checkCaptures() {
                        val tickets = reservations.Tickets(7)
                        check(tickets.Batch(3).end() == 10)
                        val counter = tickets.counter()
                        check(counter.next() == 7 && counter.next() == 8)
                        check(tickets.counter().next() == 7)
                        check(tickets.label == "label")
                        val read = tickets.reader()
                        check(!tickets.ready())
                        try {
                            read()
                            check(false)
                        } catch (e: RuntimeException) {
                            check(e.message == "lateinit property prefix has not been initialized")
                        }
                        tickets.prefix = "new-"
                        check(tickets.ready() && read() == "new-suffix")
                    }
                    fun checkBookings() {
                        check(reservations.pending() === Booking.Pending)
                        check(status(reservations.pending()) == 0)
                        check(Booking.Pending.toString() == "Pending")
                        check(Decision.values()[1] === Decision.DECLINED)
                        check(status(Decision.valueOf("APPROVED")) == 1)
                        check(status(Decision.DECLINED) == -1)
                        check(Decision.DECLINED > Decision.APPROVED)
                        check(Decision.DECLINED.ordinal == 1 && Decision.APPROVED.name == "APPROVED")
                    }
                    fun report(n: dynamic) = println(n)
                    fun main() {
                        val s: dynamic = "abcd".toUtf8()
                        for ((a, b) in s.gmatch(s, "(%a)(%a)".toUtf8())) {
                            report(a)
                            report(b)
                        }
                        report(seatsLeft(12))
                        report(reservations.available(Group()))
                        report(total(6))
                        report(checked(Group()))
                        report(checked(1))
                        require(checked(null) == -1)
                        check(total(2) == 1)
                        check(firstReserved(2) == 2 && firstReserved(8) == 4)
                        check(sumSeats(Array(5) { it + 1 }) == 15)
                        check(5.convert { this + 1 } == 6)
                        check(remaining(-1) == 0 && remaining(5) == 6)
                        check(5.mapSeat { it + 2 } == 7)
                        check(Group().remaining() == 8)
                        check(reservations.Reservation.defaultCount == reservationCount())
                        val squares = IntArray(4) { it * it }
                        checkExternalBindings()
                        checkCallableMetadata()
                        checkPropertyReferences()
                        checkCaptures()
                        checkBookings()
                        check(squares[3] == 9)
                        val bytes = ByteArray(3) { (126 + it).toByte() }
                        val shorts = shortArrayOf(32767, -1)
                        check(bytes[2] + shorts[0] == 32639)
                        val scalar = 16777217.toFloat()
                        check(scalar.toDouble() == 16777217.0)
                        check(floatArrayOf(scalar)[0].toInt() == 16777216)
                        check(doubleArrayOf(1.0, 0.0)[0] / 0.0 == Double.POSITIVE_INFINITY)
                        check(shorts.getOrNull(2) == null)
                        val ratio = try {
                            reservations.divide(9, squares[0])
                        } catch (e: ArithmeticException) {
                            42
                        }
                        check(ratio == 42)
                        check(squares.getOrElse(4) { 7 } == 7)
                        val outside = try {
                            squares[4]
                        } catch (e: IndexOutOfBoundsException) {
                            42
                        }
                        check(outside == 42)
                        val seats = arrayOfNulls<Int>(2)
                        seats[0] = checked(Group())
                        check(seats.size == 2 && seats[0] == 5 && seats[1] == null)
                        check(arrayOf(1, 2)[1] == 2)
                        var seen = 0
                        for ((index, seat) in seats.withIndex()) {
                            check(seat == seats[index])
                            seen++
                        }
                        for (seat in seats) seen++
                        for (index in seats.indices) seen += index
                        check(seen == 5)
                        check(reservations.adjust(seen) { it + 1 } == 6)
                        val offset = reservations.adder(2)
                        check(reservations.adjust(3) { offset(it) + seen } == 10)
                        val generated = reservations.generate(3) { offset(it) + seen }
                        check(generated.size == 3 && generated[0] == 7 && generated[2] == 9)
                        check(reservations.seats(*seats, null) == 3)
                        check(reservations.seats() == 0)
                        report(s.sub(s, *s.find(s, "bc".toUtf8())))
                        report(s.format("%d:%d:%d".toUtf8(), *s.find(s, "bc".toUtf8()), 9))
                    }
                """.trimIndent(),
            )
            task.compileWithCli()
            assertTrue(script.isFile)
            System.getProperty("lua.test.$tool")?.let { interpreter ->
                val stdout = ByteArrayOutputStream()
                exec.exec {
                    it.commandLine(interpreter, script.absolutePath)
                    it.standardOutput = stdout
                }
                assertEquals(listOf("a", "b", "c", "d", "7", "8", "9", "5", "-1", "bc", "2:3:9"), stdout.toString().trim().lines())
            }
        }
    }
}

// ProjectBuilder has no Gradle worker execution context. Exercise the produced arguments
// here and the actual Gradle compile and link tasks in MppDslLuaIT.
internal fun Kotlin2LuaCompile.compileWithCli() {
    val diagnostics = ByteArrayOutputStream()
    val exec = project.objects.newInstance<LuaFrontendTest.Services>().execOperations
    val result = exec.javaexec {
        it.classpath = defaultCompilerClasspath
        it.mainClass.set(KotlinCompilerClass.LUA)
        it.args(createCompilerArguments().toArgumentStrings())
        it.errorOutput = diagnostics
        it.isIgnoreExitValue = true
    }
    if (result.exitValue != 0) throw GradleException(diagnostics.toString())
}
