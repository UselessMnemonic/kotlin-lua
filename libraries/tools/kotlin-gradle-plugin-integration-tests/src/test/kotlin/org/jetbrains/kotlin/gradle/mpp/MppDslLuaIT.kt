/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.gradle.mpp

import org.gradle.util.GradleVersion
import org.jetbrains.kotlin.gradle.testbase.*
import org.jetbrains.kotlin.gradle.uklibs.addPublishedProjectToRepositories
import org.jetbrains.kotlin.gradle.uklibs.publish
import org.jetbrains.kotlin.gradle.util.replaceText
import org.jetbrains.kotlin.test.TestMetadata
import kotlin.io.path.appendText
import kotlin.io.path.deleteExisting

@MppGradlePluginTests
class MppDslLuaIT : KGPBaseTest() {
    @GradleTest
    @TestMetadata("new-mpp-lua-library")
    fun consumePublishedLibrary(gradleVersion: GradleVersion) {
        val library = project("new-mpp-lua-library", gradleVersion).publish()
        project("new-mpp-lua", gradleVersion) {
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
        project("new-mpp-lua", gradleVersion) {
            build("linkTestKotlinLua", "linkTestKotlinLuau") {
                assertTasksExecuted(":compileTestKotlinLua", ":compileTestKotlinLuau", ":linkTestKotlinLua", ":linkTestKotlinLuau")
                assertFileExists(projectPath.resolve("build/lua/lua/testExecutable/tests.lua"))
                assertFileExists(projectPath.resolve("build/lua/luau/testExecutable/tests.lua"))
            }
        }
    }

    @GradleTest
    @TestMetadata("new-mpp-lua")
    fun assembleNamedBinaries(gradleVersion: GradleVersion) {
        project("new-mpp-lua", gradleVersion, buildOptions = defaultBuildOptions.copy(buildCacheEnabled = true)) {
            enableLocalBuildCache(workingDir.resolve("lua-build-cache"))
            val compilations = listOf(":compileKotlinLua", ":compileKotlinLuau")
            val links = listOf(":linkLegacyLua", ":linkModernLua", ":linkGameLuau")
            val tasks = compilations + links
            build("assemble") {
                assertTasksExecuted(tasks)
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
