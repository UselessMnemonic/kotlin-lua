/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.gradle.mpp

import org.gradle.api.logging.LogLevel
import org.gradle.util.GradleVersion
import org.jetbrains.kotlin.gradle.internals.asFinishLogMessage
import org.jetbrains.kotlin.gradle.plugin.PropertiesProvider
import org.jetbrains.kotlin.gradle.plugin.mpp.uklibs.consumption.KmpResolutionStrategy
import org.jetbrains.kotlin.gradle.plugin.mpp.uklibs.publication.KmpPublicationStrategy
import org.jetbrains.kotlin.gradle.tasks.KotlinCompilerExecutionStrategy
import org.jetbrains.kotlin.gradle.testbase.*
import org.jetbrains.kotlin.gradle.uklibs.addPublishedProjectToRepositories
import org.jetbrains.kotlin.gradle.uklibs.publish
import org.jetbrains.kotlin.gradle.util.replaceText
import org.jetbrains.kotlin.test.TestMetadata
import kotlin.io.path.appendText
import kotlin.io.path.deleteExisting
import kotlin.io.path.writeText
import kotlin.test.assertEquals

@MppGradlePluginTests
class MppDslLuaIT : KGPBaseTest() {
    @GradleTest
    @TestMetadata("new-mpp-lua")
    fun incrementalKlibCompilation(gradleVersion: GradleVersion) {
        val options = defaultBuildOptions.copy(logLevel = LogLevel.DEBUG)
        project("new-mpp-lua", gradleVersion, buildOptions = options) {
            val lua = kotlinSourcesDir("luaMain").resolve("Value.kt")
            val luau = kotlinSourcesDir("luauMain").resolve("Value.kt")
            val tasks = listOf(":compileKotlinLua", ":compileKotlinLuau")
            for (file in listOf(lua, luau)) file.writeText("fun value(): Int = 1")
            build(*tasks.toTypedArray()) {
                assertTasksExecuted(tasks)
            }

            for (file in listOf(lua, luau)) file.writeText("fun value(): Int = 2")
            build(*tasks.toTypedArray()) {
                assertTasksExecuted(tasks)
                assertIncrementalCompilation(relativeToProject(listOf(lua, luau)))
            }

            lua.writeText("fun value(): Int = 3")
            build(*tasks.toTypedArray()) {
                assertTasksExecuted(":compileKotlinLua")
                assertTasksUpToDate(":compileKotlinLuau")
                assertIncrementalCompilation(relativeToProject(listOf(lua)))
            }
        }
    }

    @GradleTest
    @TestMetadata("new-mpp-lua-library")
    fun consumePublishedLibrary(gradleVersion: GradleVersion) = consumePublishedLibrary(gradleVersion, useUklib = false)

    @GradleTest
    @TestMetadata("new-mpp-lua-library")
    fun consumePublishedUklib(gradleVersion: GradleVersion) = consumePublishedLibrary(gradleVersion, useUklib = true)

    private fun consumePublishedLibrary(gradleVersion: GradleVersion, useUklib: Boolean) {
        val producer = project("new-mpp-lua-library", gradleVersion)
        if (useUklib) {
            val strategy = KmpPublicationStrategy.UklibPublicationInASingleComponentWithKMPPublication
            producer.gradleProperties.appendText("\n${PropertiesProvider.PropertyNames.KOTLIN_KMP_PUBLICATION_STRATEGY}=${strategy.propertyName}\n")
        }
        producer.build("assemble") {
            assertTasksExecuted(":compileKotlinServer", ":compileKotlinClient")
            assertFileExists(producer.projectPath.resolve("build/lua/server/main/new-mpp-lua-library.klib"))
            assertFileExists(producer.projectPath.resolve("build/lua/client/main/new-mpp-lua-library.klib"))
        }
        val library = producer.publish()
        project("new-mpp-lua", gradleVersion, buildOptions = defaultBuildOptions.copy(runViaBuildToolsApi = false)) {
            if (useUklib) {
                assertFileExists(library.rootComponent.uklib.toPath())
                val strategy = KmpResolutionStrategy.InterlibraryUklibAndPSMResolution_PreferUklibs
                gradleProperties.appendText("\n${PropertiesProvider.PropertyNames.KOTLIN_KMP_RESOLUTION_STRATEGY}=${strategy.propertyName}\n")
            }
            addPublishedProjectToRepositories(library)
            buildGradleKts.replaceText(
                "sourceSets.commonTest.dependencies",
                """
                sourceSets.commonMain.dependencies { implementation("${library.rootCoordinate}") }
                sourceSets.commonTest.dependencies
                """.trimIndent()
            )
            projectPath.resolve("src/luaMain/kotlin/Puc.kt").appendText("\nfun fromLibrary() = library.serverValue()\n")
            projectPath.resolve("src/luauMain/kotlin/Luau.kt").appendText("\nfun fromLibrary() = library.clientValue()\n")
            projectPath.resolve("src/luaCommonMain/kotlin/Main.kt").replaceText("sum()", "library.result()")
            build("linkLegacyLua", "linkModernLua", "linkGameLuau") {
                assertTasksExecuted(":linkLegacyLua", ":linkModernLua", ":linkGameLuau")
            }
            if (useUklib) {
                val fragments = buildScriptReturn {
                    listOf("lua", "luau").associateWith { name ->
                        val main = kotlinMultiplatform.targets.getByName(name).compilations.getByName("main")
                        main.compileDependencyFiles.files.filter { it.isDirectory && it.name in setOf("serverMain", "clientMain") }
                            .map { it.name }
                    }
                }.buildAndReturn()
                assertEquals(mapOf("lua" to listOf("serverMain"), "luau" to listOf("clientMain")), fragments)
            }
        }
    }

    @GradleTest
    @TestMetadata("new-mpp-lua")
    fun linkCommonTests(gradleVersion: GradleVersion) {
        val options = defaultBuildOptions.copy(compilerExecutionStrategy = KotlinCompilerExecutionStrategy.IN_PROCESS)
        project("new-mpp-lua", gradleVersion, buildOptions = options) {
            build("linkTestKotlinLua", "linkTestKotlinLuau") {
                assertOutputContains(KotlinCompilerExecutionStrategy.IN_PROCESS.asFinishLogMessage)
                assertTasksExecuted(":compileTestKotlinLua", ":compileTestKotlinLuau", ":linkTestKotlinLua", ":linkTestKotlinLuau")
                assertFileExists(projectPath.resolve("build/lua/lua/testExecutable/tests.lua"))
                assertFileExists(projectPath.resolve("build/lua/luau/testExecutable/tests.lua"))
            }
        }
    }

    @GradleTest
    @TestMetadata("new-mpp-lua")
    fun assembleNamedBinaries(gradleVersion: GradleVersion) {
        val options = defaultBuildOptions.copy(buildCacheEnabled = true, compilerExecutionStrategy = KotlinCompilerExecutionStrategy.DAEMON)
        project("new-mpp-lua", gradleVersion, buildOptions = options) {
            enableLocalBuildCache(workingDir.resolve("lua-build-cache"))
            val compilations = listOf(":compileKotlinLua", ":compileKotlinLuau")
            val links = listOf(":linkLegacyLua", ":linkModernLua", ":linkGameLuau")
            val tasks = compilations + links
            build("assemble") {
                assertTasksExecuted(tasks)
                assertOutputContains(KotlinCompilerExecutionStrategy.DAEMON.asFinishLogMessage)
                assertFileExists(projectPath.resolve("build/bin/lua/legacy/legacy.lua"))
                assertFileExists(projectPath.resolve("build/bin/lua/modern/modern.lua"))
                assertFileExists(projectPath.resolve("build/bin/luau/game/game.lua"))
            }
            build("assemble") {
                assertTasksUpToDate(tasks)
            }

            // Restore the scripts without changing the entry KLIBs or rebuilding the compilations.
            projectPath.resolve("build/bin/lua/legacy/legacy.lua").deleteExisting()
            projectPath.resolve("build/bin/lua/modern/modern.lua").deleteExisting()
            projectPath.resolve("build/bin/luau/game/game.lua").deleteExisting()
            build("assemble") {
                assertTasksUpToDate(compilations)
                assertTasksFromCache(*links.toTypedArray())
            }

            buildGradleKts.replaceText("-Xlua-integer-width=64", "-Xlua-integer-width=32")
            build("assemble") {
                assertTasksExecuted(":linkModernLua")
                assertTasksUpToDate(tasks - ":linkModernLua")
            }
        }
    }
}
