/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.gradle.tasks

import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dependencyResolutionTests.kotlinBuildDeps
import org.jetbrains.kotlin.gradle.dependencyResolutionTests.mavenCentralCacheRedirector
import org.jetbrains.kotlin.gradle.dsl.multiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.*
import org.jetbrains.kotlin.gradle.util.buildProjectWithMPP
import org.jetbrains.kotlin.gradle.util.enableDefaultStdlibDependency
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalKotlinGradlePluginApi::class)
class LuaCompilerPluginTest {
    class AllOpenForLuaMain : KotlinCompilerPluginSupportPlugin {
        override fun isApplicable(kotlinCompilation: KotlinCompilation<*>) =
            kotlinCompilation.platformType == KotlinPlatformType.lua && kotlinCompilation.name == KotlinCompilation.MAIN_COMPILATION_NAME

        override fun applyToCompilation(kotlinCompilation: KotlinCompilation<*>) =
            kotlinCompilation.target.project.provider { listOf(SubpluginOption("annotation", "sample.OpenMe")) }

        override fun getCompilerPluginId() = "org.jetbrains.kotlin.allopen"
        override fun getPluginArtifact() = JetBrainsSubpluginArtifact("kotlin-allopen-compiler-plugin-embeddable")
    }

    @Test
    fun compilerPluginsApplyOnlyToSelectedCompilations() {
        val project = buildProjectWithMPP(preApplyCode = { enableDefaultStdlibDependency(false) })
        project.repositories.kotlinBuildDeps()
        project.repositories.mavenCentralCacheRedirector()
        val kotlin = project.multiplatformExtension
        val targets = listOf(kotlin.lua("server"), kotlin.luau("game"))
        for (target in targets) {
            target.compilations.getByName("main").defaultSourceSet.dependencies {
                implementation(project.files(requireNotNull(System.getProperty("luaCommonMetadata"))))
            }
        }
        project.plugins.apply(AllOpenForLuaMain::class.java)
        project.evaluate()

        project.file("src/commonMain/kotlin/Example.kt").apply {
            parentFile.mkdirs()
            writeText("""
                package sample

                annotation class OpenMe
                @OpenMe class Base { fun answer() = "base" }
                class Child : Base() { override fun answer() = "OK" }
            """.trimIndent())
        }
        val option = "plugin:org.jetbrains.kotlin.allopen:annotation=sample.OpenMe"
        for (target in targets) {
            val main = target.compilations.getByName("main").compileTaskProvider.get() as Kotlin2LuaCompile
            val test = target.compilations.getByName("test").compileTaskProvider.get() as Kotlin2LuaCompile
            main.compileWithCli()
            assertTrue(main.outputFile.get().asFile.isFile)
            assertTrue(option in main.createCompilerArguments().pluginOptions)
            val testArgs = test.createCompilerArguments()
            assertFalse(option in testArgs.pluginOptions)
            assertFalse(testArgs.pluginClasspaths.any { "kotlin-allopen-compiler-plugin" in it })
        }
    }
}
