/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.gradle.tasks

import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dsl.multiplatformExtension
import org.jetbrains.kotlin.gradle.internal.attributes.LuaAttributes
import org.jetbrains.kotlin.gradle.plugin.mpp.uklibs.consumption.KmpResolutionStrategy
import org.jetbrains.kotlin.gradle.plugin.mpp.uklibs.consumption.uklibViewAttribute
import org.jetbrains.kotlin.gradle.util.buildProject
import org.jetbrains.kotlin.gradle.util.buildProjectWithMPP
import org.jetbrains.kotlin.gradle.util.enableDefaultStdlibDependency
import org.jetbrains.kotlin.gradle.util.setUklibPublicationStrategy
import org.jetbrains.kotlin.gradle.util.setUklibResolutionStrategy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalKotlinGradlePluginApi::class)
class LuaVariantResolutionTest {
    @Test
    fun namedTargetsResolveMatchingMainKlibByDialect() {
        checkProjectDependencies(useUklib = false)
    }

    @Test
    fun namedTargetsResolveMatchingUklibViewByDialect() {
        checkProjectDependencies(useUklib = true)
    }

    private fun checkProjectDependencies(useUklib: Boolean) {
        val root = buildProject()
        fun module(name: String) = buildProjectWithMPP(
            projectBuilder = { withParent(root).withName(name) },
            preApplyCode = {
                enableDefaultStdlibDependency(false)
                if (useUklib) {
                    setUklibPublicationStrategy()
                    setUklibResolutionStrategy(KmpResolutionStrategy.InterlibraryUklibAndPSMResolution_PreferUklibs)
                }
            },
        )

        val dependency = module("dependency")
        val producer = module("producer")
        val consumer = module("consumer")
        val base = dependency.multiplatformExtension
        val library = producer.multiplatformExtension
        val application = consumer.multiplatformExtension
        val targets = listOf(
            Triple(application.lua("server"), "lua", listOf(library.lua("puc"), base.lua())),
            Triple(application.luau("client"), "luau", listOf(library.luau("game"), base.luau())),
        )
        library.apply { sourceSets.commonMain.dependencies { implementation(dependency) } }
        application.apply { sourceSets.commonMain.dependencies { implementation(producer) } }

        root.evaluate()
        dependency.evaluate()
        producer.evaluate()
        consumer.evaluate()

        for ((consuming, dialect, producers) in targets) {
            val main = consuming.compilations.getByName("main")
            val classpath = consumer.configurations.getByName(main.compileDependencyConfigurationName)
            val artifacts = classpath.incoming.artifacts.artifacts
            val attribute = if (useUklib) uklibViewAttribute else LuaAttributes.dialect
            assertEquals(setOf(dialect), artifacts.map { it.variant.attributes.getAttribute(attribute) }.toSet())
            val files = producers.map { it.project.file("build/lua/${it.name}/main/${it.project.name}.klib") }
            assertEquals(files.toSet(), artifacts.map { it.file }.toSet())
            val tasks = producers.map { it.compilations.getByName("main").compileTaskProvider.get() }
            assertEquals(tasks.toSet(), classpath.buildDependencies.getDependencies(null))
            for (task in tasks) {
                val assemble = task.project.tasks.getByName("assemble")
                assertTrue(task in assemble.taskDependencies.getDependencies(assemble))
            }
        }
    }
}
