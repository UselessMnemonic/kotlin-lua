/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.gradle.tasks

import org.gradle.api.Project
import org.jetbrains.kotlin.cli.common.arguments.K2LuaCompilerArguments
import org.jetbrains.kotlin.cli.common.arguments.parseCommandLineArguments
import org.jetbrains.kotlin.compilerRunner.toArgumentStrings
import org.jetbrains.kotlin.gradle.dsl.KotlinLuaCompilerOptionsDefault
import org.jetbrains.kotlin.gradle.dsl.LuaTarget
import org.jetbrains.kotlin.gradle.plugin.CreateCompilerArgumentsContext
import org.jetbrains.kotlin.gradle.plugin.KotlinCompilerArgumentsProducer.ArgumentType
import org.jetbrains.kotlin.gradle.util.buildProjectWithMPP
import org.jetbrains.kotlin.gradle.utils.newInstance
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class KotlinLuaCompilerArgumentsProducerTest {
    private fun Project.compileTask(name: String): Kotlin2LuaCompile {
        val options = objects.newInstance<KotlinLuaCompilerOptionsDefault>()
        return tasks.register(name, Kotlin2LuaCompile::class.java, options).get().apply {
            multiPlatformEnabled.set(true)
            destinationDirectory.set(layout.buildDirectory.dir("lua output"))
            outputFileName.set("$name.lua")
        }
    }

    @Test
    fun primitiveArgumentsDoNotResolveSourcesOrLibraries() {
        val project = buildProjectWithMPP()
        val producer = project.compileTask("gameMain")
        val structure = producer.multiplatformStructure
        structure.fragments.add(K2MultiplatformStructure.Fragment("gameMain", project.files(), project.files(), project.files()))
        val unresolved = project.files(project.provider<Any> { error("Unexpected resolution") })
        producer.source(unresolved)
        producer.libraries.from(unresolved)
        val args = producer.createCompilerArguments(CreateCompilerArgumentsContext(setOf(ArgumentType.Primitive)))
        assertEquals(listOf("gameMain"), args.fragments.toList())
        assertNull(args.luaTarget)
        assertNull(args.libraries)
        assertEquals(emptyList(), args.fragmentSources.toList())
        assertEquals(emptyList(), args.freeArgs)
    }

    @Test
    fun namedCompilationsRoundTripThroughCli() {
        val project = buildProjectWithMPP()
        val metadata = project.file("common metadata")
        for ((name, target) in listOf("game" to LuaTarget.LUAU, "legacy" to LuaTarget.LUA_5_1, "modern" to LuaTarget.LUA_5_3)) {
            for (suffix in listOf("Main", "Test")) {
                val common = "common$suffix"
                val leaf = "$name$suffix"
                fun source(fragment: String, text: String) = project.file("src/$fragment/kotlin/Seats.kt").apply {
                    parentFile.mkdirs()
                    writeText(text)
                }

                val shared = source(common, "expect fun reservationCount(): Int")
                val actual = source(leaf, "actual fun reservationCount(): Int = 2")
                val producer = project.compileTask(leaf)
                val structure = producer.multiplatformStructure
                fun fragment(name: String, source: File) =
                    K2MultiplatformStructure.Fragment(name, project.files(source), project.files(), project.files())

                structure.fragments.set(listOf(fragment(common, shared), fragment(leaf, actual)))
                structure.refinesEdges.add(K2MultiplatformStructure.RefinesEdge(leaf, common))
                val options = producer.compilerOptions
                options.luaTarget.set(target)
                if (target == LuaTarget.LUA_5_3) {
                    options.freeCompilerArgs.addAll("-Xlua-integer-width=64", "-Xlua-long-as-number", "-Xlua-strong-number-check")
                }
                val script = project.file("build/lua output/$leaf.lua")
                producer.source(shared, actual)
                producer.libraries.from(metadata)
                val arguments = producer.createCompilerArguments().toArgumentStrings()
                val cli = parseCommandLineArguments<K2LuaCompilerArguments>(arguments)
                assertEquals(target.target, cli.luaTarget)
                assertEquals(if (target == LuaTarget.LUA_5_3) "64" else null, cli.luaIntegerWidth)
                assertEquals(target == LuaTarget.LUA_5_3, cli.luaStrongNumberCheck)
                assertEquals(target == LuaTarget.LUA_5_3, cli.luaLongAsNumber)
                assertEquals(script.absolutePath, cli.outputFile)
                assertEquals(listOf(project.projectDir.absolutePath), cli.relativePathBases.toList())
                assertEquals(listOf("src/$common/kotlin/Seats.kt", "src/$leaf/kotlin/Seats.kt").sorted(), producer.klibSourcePaths)
                assertEquals(true, cli.multiPlatform)
                assertEquals(metadata.absolutePath, cli.libraries)
                assertEquals(listOf(common, leaf), cli.fragments.toList())
                assertEquals(listOf("$leaf:$common"), cli.fragmentRefines.toList())
                assertEquals(setOf("$common:$shared", "$leaf:$actual"), cli.fragmentSources.toSet())
                assertEquals(setOf(shared.absolutePath, actual.absolutePath), cli.freeArgs.toSet())
            }
        }
    }
}
