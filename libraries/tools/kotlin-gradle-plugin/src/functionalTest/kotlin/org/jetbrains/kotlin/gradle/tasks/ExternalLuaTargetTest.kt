/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.gradle.tasks

import org.jetbrains.kotlin.gradle.dependencyResolutionTests.kotlinBuildDeps
import org.jetbrains.kotlin.gradle.dependencyResolutionTests.mavenCentralCacheRedirector
import org.jetbrains.kotlin.gradle.dsl.KotlinLuaCompilerOptions
import org.jetbrains.kotlin.gradle.dsl.LuaTarget
import org.jetbrains.kotlin.gradle.dsl.multiplatformExtension
import org.jetbrains.kotlin.gradle.internal.attributes.LuaAttributes
import org.jetbrains.kotlin.gradle.plugin.KotlinPlatformType
import org.jetbrains.kotlin.gradle.plugin.mpp.external.*
import org.jetbrains.kotlin.gradle.plugin.mpp.external.ExternalKotlinCompilationDescriptor.CompilationFactory
import org.jetbrains.kotlin.gradle.plugin.mpp.external.ExternalKotlinTargetDescriptor.TargetFactory
import org.jetbrains.kotlin.gradle.util.buildProjectWithMPP
import org.jetbrains.kotlin.gradle.util.enableDefaultStdlibDependency
import kotlin.test.*

class ExternalLuaTargetTest {
    private class Target(delegate: Delegate) : DecoratedExternalKotlinTarget(delegate)
    private class Compilation(delegate: Delegate) : DecoratedExternalKotlinCompilation(delegate)

    @Test
    fun externalCompilationsUseLuaTaskAndTargetOptions() {
        for (dialect in LuaTarget.values()) {
            val project = buildProjectWithMPP(preApplyCode = { enableDefaultStdlibDependency(false) })
            project.repositories.kotlinBuildDeps()
            project.repositories.mavenCentralCacheRedirector()
            val kotlin = project.multiplatformExtension
            val target = kotlin.createExternalKotlinTarget<Target> {
                targetName = "custom"
                platformType = KotlinPlatformType.lua
                targetFactory = TargetFactory(::Target)
            }
            val options = assertIs<KotlinLuaCompilerOptions>(target.compilerOptions)
            assertFalse(options.luaTarget.isPresent)
            val main = target.createCompilation<Compilation> {
                compilationName = "main"
                compilationFactory = CompilationFactory(::Compilation)
                defaultSourceSet = kotlin.sourceSets.maybeCreate("customMain")
            }
            main.defaultSourceSet.dependencies {
                implementation(project.files(requireNotNull(System.getProperty("luaCommonMetadata"))))
            }
            options.luaTarget.set(dialect)
            options.allWarningsAsErrors.set(true)
            project.evaluate()

            val task = assertIs<Kotlin2LuaCompile>(main.compileTaskProvider.get())
            assertEquals(dialect, task.compilerOptions.luaTarget.get())
            assertTrue(task.compilerOptions.allWarningsAsErrors.get())
            val classpath = project.configurations.getByName(main.compileDependencyConfigurationName)
            assertEquals(if (dialect == LuaTarget.LUAU) "luau" else "lua", classpath.attributes.getAttribute(LuaAttributes.dialect))
            project.file("src/customMain/kotlin/Library.kt").apply {
                parentFile.mkdirs()
                writeText("fun answer() = 42")
            }
            task.compileWithCli()
            assertEquals(task.outputFile.get().asFile, main.output.classesDirs.singleFile)
            assertTrue(main.output.classesDirs.singleFile.isFile)
        }
    }
}
