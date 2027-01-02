/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.gradle.mpp

import org.gradle.api.logging.LogLevel
import org.gradle.util.GradleVersion
import org.jetbrains.kotlin.gradle.internals.asFinishLogMessage
import org.jetbrains.kotlin.gradle.tasks.KotlinCompilerExecutionStrategy
import org.jetbrains.kotlin.gradle.testbase.*
import org.jetbrains.kotlin.gradle.uklibs.addPublishedProjectToRepositories
import org.jetbrains.kotlin.gradle.uklibs.publish
import org.jetbrains.kotlin.gradle.util.replaceText
import org.jetbrains.kotlin.test.TestMetadata
import kotlin.io.path.appendText
import kotlin.io.path.deleteExisting
import kotlin.io.path.writeText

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
                assertCompiledKotlinSources(relativeToProject(listOf(lua, luau)), output)
            }

            lua.writeText("fun value(): Int = 3")
            build(*tasks.toTypedArray()) {
                assertTasksExecuted(":compileKotlinLua")
                assertTasksUpToDate(":compileKotlinLuau")
                assertCompiledKotlinSources(relativeToProject(listOf(lua)), output)
            }
        }
    }

    @GradleTest
    @TestMetadata("new-mpp-lua-library")
    fun consumePublishedLibrary(gradleVersion: GradleVersion) {
        val producer = project("new-mpp-lua-library", gradleVersion)
        producer.build("assemble") {
            assertTasksExecuted(":compileKotlinServer", ":compileKotlinClient")
            assertFileExists(producer.projectPath.resolve("build/lua/server/main/new-mpp-lua-library.klib"))
            assertFileExists(producer.projectPath.resolve("build/lua/client/main/new-mpp-lua-library.klib"))
        }
        val library = producer.publish()
        project("new-mpp-lua", gradleVersion, buildOptions = defaultBuildOptions.copy(runViaBuildToolsApi = false)) {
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
