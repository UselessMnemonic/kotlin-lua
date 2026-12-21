/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.gradle.tasks

import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.process.ExecOperations
import org.jetbrains.kotlin.compilerRunner.toArgumentStrings
import org.jetbrains.kotlin.gradle.dependencyResolutionTests.kotlinBuildDeps
import org.jetbrains.kotlin.gradle.dependencyResolutionTests.mavenCentralCacheRedirector
import org.jetbrains.kotlin.gradle.dsl.KotlinLuaCompilerOptionsDefault
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.dsl.LuaTarget
import org.jetbrains.kotlin.gradle.plugin.COMPILER_CLASSPATH_CONFIGURATION_NAME
import org.jetbrains.kotlin.gradle.plugin.getKotlinPluginVersion
import org.jetbrains.kotlin.gradle.util.buildProjectWithMPP
import org.jetbrains.kotlin.gradle.utils.newInstance
import java.io.ByteArrayOutputStream
import javax.inject.Inject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LuaFrontendTest {
    private val errorPattern = Regex("""(?:.*: )?error: (.+)""")

    abstract class Services {
        @get:Inject
        abstract val execOperations: ExecOperations
    }

    @Test
    fun compileMultiplatformSources() {
        val project = buildProjectWithMPP()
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
                expect fun reservationCount(): Int
                fun seatsLeft(capacity: SeatCount): SeatCount = capacity - reservationCount()
            """.trimIndent(),
        )
        val exec = project.objects.newInstance<Services>().execOperations
        val metadata = project.files(requireNotNull(System.getProperty("luaCommonMetadata")))
        for ((name, target) in listOf("gameMain" to LuaTarget.LUAU, "legacyMain" to LuaTarget.LUA_5_1)) {
            val leaf = sourceSets.create(name)
            leaf.dependsOn(common)
            val inputs = leaf.dependsOn + leaf
            val structure = project.objects.newInstance<K2MultiplatformStructure>()
            structure.fragments.set(inputs.map {
                K2MultiplatformStructure.Fragment(it.name, it.kotlin, project.files(), project.files())
            })
            structure.refinesEdges.set(leaf.dependsOn.map { K2MultiplatformStructure.RefinesEdge(leaf.name, it.name) })
            val options = project.objects.newInstance<KotlinLuaCompilerOptionsDefault>()
            options.luaTarget.set(target)
            options.freeCompilerArgs.add("-Xrender-internal-diagnostic-names")
            options.freeCompilerArgs.add("-Xverify-ir=error")
            val script = project.file("build/$name/seating.lua")
            val producer = KotlinLuaCompilerArgumentsProducer(
                options, structure, project.files(inputs.map { it.kotlin }).asFileTree, metadata, script
            )

            fun compile(actual: String, expectedExitCode: Int): List<String> {
                source(name, "$actual\nfun main() { println(seatsLeft(12)) }")
                val output = ByteArrayOutputStream()
                val result = exec.javaexec {
                    it.classpath = compiler
                    it.mainClass.set("org.jetbrains.kotlin.cli.lua.K2LuaCompiler")
                    it.args(producer.createCompilerArguments().toArgumentStrings())
                    it.errorOutput = output
                    it.isIgnoreExitValue = true
                }
                assertEquals(expectedExitCode, result.exitValue, output.toString())
                return output.toString().lineSequence()
                    .mapNotNull { errorPattern.matchEntire(it)?.groupValues?.get(1) }
                    .toList()
            }

            val errors = compile("actual fun reservationCount(): String = \"two\"", 1)
            assertEquals("[EXPECT_ACTUAL_INCOMPATIBLE_RETURN_TYPE]", errors.single().substringBefore(' '))
            assertFalse(script.exists())
            assertEquals(emptyList(), compile("actual fun reservationCount(): Int = 5", 0))
            assertTrue(script.isFile)
            val tool = if (target == LuaTarget.LUAU) "luau" else "lua5.1"
            System.getProperty("lua.test.$tool")?.let { interpreter ->
                val stdout = ByteArrayOutputStream()
                exec.exec {
                    it.commandLine(interpreter, script.absolutePath)
                    it.standardOutput = stdout
                }
                assertEquals("7", stdout.toString().trim())
            }
        }
    }
}
