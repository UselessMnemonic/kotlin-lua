/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.gradle.tasks

import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dsl.multiplatformExtension
import org.jetbrains.kotlin.gradle.targets.lua.testing.KotlinLuaTest
import org.jetbrains.kotlin.gradle.util.buildProjectWithMPP
import org.jetbrains.kotlin.gradle.util.enableDefaultStdlibDependency
import org.jetbrains.kotlin.gradle.util.propertiesExtension
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

@OptIn(ExperimentalKotlinGradlePluginApi::class)
class LuaTestTaskTest {
    @Test
    fun incrementalCompilationCanBeDisabledForLuaKlibs() {
        val project = buildProjectWithMPP(preApplyCode = {
            enableDefaultStdlibDependency(false)
            propertiesExtension.set("kotlin.incremental.lua", "false")
        })
        val target = project.multiplatformExtension.lua()
        project.evaluate()

        for (compilation in target.compilations) {
            val task = compilation.compileTaskProvider.get() as Kotlin2LuaCompile
            assertFalse(task.isIncrementalCompilationEnabled())
        }
    }

    @Test
    fun namedRunsShareTheTestLinkAndKeepIndependentFilters() {
        val project = buildProjectWithMPP(preApplyCode = { enableDefaultStdlibDependency(false) })
        val kotlin = project.multiplatformExtension
        val targets = listOf(kotlin.lua("server"), kotlin.luau("game"))
        for (target in targets) {
            target.testRuns.create("smoke") { run ->
                run.filter { includeTestsMatching("SumTest.*") }
            }
        }
        project.evaluate()

        assertEquals(targets.toSet(), kotlin.testableTargets.toSet())
        for (target in targets) {
            val default = target.testRuns.getByName("test")
            val smoke = target.testRuns.getByName("smoke")
            assertSame(target.compilations.getByName("test"), smoke.executionSource.compilation)
            assertEquals("${target.name}Test", default.executionTask.name)
            assertEquals("${target.name}SmokeTest", smoke.executionTask.name)
            val first = default.executionTask.get()
            val second = smoke.executionTask.get()
            assertTrue(first.includePatterns.isEmpty())
            assertEquals(setOf("SumTest.*"), second.includePatterns)
            assertEquals(first.script.get(), second.script.get())
            val link = first.taskDependencies.getDependencies(first).filterIsInstance<KotlinLuaLink>().single()
            assertSame(link, second.taskDependencies.getDependencies(second).filterIsInstance<KotlinLuaLink>().single())
            val aggregate = project.tasks.getByName("allTests")
            assertTrue(second in aggregate.taskDependencies.getDependencies(aggregate))
        }
    }

    @Test
    fun testLinksUseTheirOwnCompilationAndParticipateInVerification() {
        val project = buildProjectWithMPP(preApplyCode = { enableDefaultStdlibDependency(false) })
        val kotlin = project.multiplatformExtension
        val targets = listOf(kotlin.lua("server") to "lua5.1", kotlin.luau("game") to "luau")
        val assertions = project.file("assertions.klib")
        kotlin.apply { sourceSets.commonTest.dependencies { implementation(project.files(assertions)) } }
        val binary = targets.first().first.binaries.executable("test")
        project.evaluate()

        for ((target, tool) in targets) {
            val run = project.tasks.getByName("${target.name}Test") as KotlinLuaTest
            assertEquals(target.name, run.targetName)
            assertEquals(System.getProperty("lua.test.$tool", tool), run.executable.get())
            val link = run.taskDependencies.getDependencies(run).filterIsInstance<KotlinLuaLink>().single()
            assertTrue(link.pluginClasspath.isEmpty)
            assertEquals(link.outputFile.get(), run.script.get())
            assertEquals(project.file("build/lua/${target.name}/testExecutable/tests.lua"), run.script.get().asFile)
            val script = run.script.get().asFile.absolutePath
            assertEquals(listOf(script), run.createTestExecutionSpec().processArgs)
            run.filter.includeTestsMatching("sample.Suite.case with spaces, punctuation")
            run.filter.excludeTestsMatching("*slow*")
            val prefix = if (tool == "luau") listOf(script, "-a") else listOf(script)
            assertEquals(
                prefix + listOf("--include=sample.Suite.case with spaces, punctuation", "--exclude=*slow*"),
                run.createTestExecutionSpec().processArgs
            )
            val compile = target.compilations.getByName("test").compileTaskProvider.get() as Kotlin2LuaCompile
            assertTrue(compile.isIncrementalCompilationEnabled())
            assertFalse(link.isIncrementalCompilationEnabled())
            assertEquals(compile.outputFile.get().asFile.absolutePath, link.createCompilerArguments().includes)
            assertEquals(compile.libraries.files, link.libraries.files)
            assertTrue(assertions in link.libraries.files)
            assertTrue(compile in link.taskDependencies.getDependencies(link))
            val aggregate = project.tasks.getByName("allTests")
            assertTrue(run in aggregate.taskDependencies.getDependencies(aggregate))
            val assemble = project.tasks.getByName("assemble")
            assertTrue(binary.linkTaskProvider.get() in assemble.taskDependencies.getDependencies(assemble))
            assertFalse(link in assemble.taskDependencies.getDependencies(assemble))
            assertFalse(binary.linkTaskProvider.get() in run.taskDependencies.getDependencies(run))
        }
    }
}
