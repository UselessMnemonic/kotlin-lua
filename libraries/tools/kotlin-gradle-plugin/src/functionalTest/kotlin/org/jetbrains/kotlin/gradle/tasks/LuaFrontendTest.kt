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

class LuaFrontendTest {
    private val errorPattern = Regex("""(?:.*: )?error: (.+)""")

    abstract class Services {
        @get:Inject
        abstract val execOperations: ExecOperations
    }

    @Test
    fun analyzeMultiplatformSources() {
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
            val producer = KotlinLuaCompilerArgumentsProducer(
                options, structure, project.files(inputs.map { it.kotlin }).asFileTree, metadata
            )

            fun analyze(actual: String): String {
                source(name, actual)
                val output = ByteArrayOutputStream()
                val result = exec.javaexec {
                    it.classpath = compiler
                    it.mainClass.set("org.jetbrains.kotlin.cli.lua.K2LuaCompiler")
                    it.args(producer.createCompilerArguments().toArgumentStrings())
                    it.errorOutput = output
                    it.isIgnoreExitValue = true
                }
                assertEquals(1, result.exitValue, output.toString())
                return output.toString().lineSequence()
                    .mapNotNull { errorPattern.matchEntire(it)?.groupValues?.get(1) }
                    .toList()
                    .also { assertEquals(1, it.size, output.toString()) }
                    .single()
            }

            assertEquals(
                "Kotlin/Lua code generation is not implemented yet.",
                analyze("actual fun reservationCount(): Int = 2"),
            )
            val error = analyze("actual fun reservationCount(): String = \"two\"")
            assertEquals("[EXPECT_ACTUAL_INCOMPATIBLE_RETURN_TYPE]", error.substringBefore(' '))
        }
    }
}
