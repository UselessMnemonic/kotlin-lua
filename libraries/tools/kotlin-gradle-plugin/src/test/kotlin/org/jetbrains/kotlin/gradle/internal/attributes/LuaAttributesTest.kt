/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.gradle.internal.attributes

import org.gradle.api.artifacts.result.ResolvedDependencyResult
import org.gradle.api.artifacts.result.UnresolvedDependencyResult
import org.gradle.testfixtures.ProjectBuilder
import org.jetbrains.kotlin.gradle.dsl.LuaTarget
import org.jetbrains.kotlin.gradle.plugin.KotlinPlatformType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class LuaAttributesTest {
    private val consumer = ProjectBuilder.builder().withName("consumer").build()
    private val producer = ProjectBuilder.builder().withName("producer").withParent(consumer).build()

    init {
        val schema = consumer.dependencies.attributesSchema
        KotlinPlatformType.setupAttributesMatchingStrategy(schema)
        LuaAttributes.setupAttributesMatchingStrategy(schema)
    }

    private fun variant(name: String, dialect: String) {
        val configuration = producer.configurations.create(name)
        configuration.isCanBeResolved = false
        configuration.isCanBeConsumed = true
        configuration.attributes.attribute(KotlinPlatformType.attribute, KotlinPlatformType.lua)
        configuration.attributes.attribute(LuaAttributes.dialect, dialect)
    }

    private fun resolve(target: LuaTarget) =
        consumer.configurations.detachedConfiguration(consumer.dependencies.project(mapOf("path" to producer.path))).run {
            LuaAttributes.forConsumer(attributes, target)
            incoming.resolutionResult.root.dependencies.single()
        }

    private fun selectedDialect(target: LuaTarget): String? =
        assertIs<ResolvedDependencyResult>(resolve(target)).resolvedVariant.attributes.getAttribute(LuaAttributes.dialect)

    @Test
    fun commonMetadataCannotFallBackToLua() {
        variant("shared", LuaAttributes.PORTABLE)
        val dependency = consumer.dependencies.project(mapOf("path" to producer.path))
        val configuration = consumer.configurations.detachedConfiguration(dependency)
        configuration.attributes.attribute(KotlinPlatformType.attribute, KotlinPlatformType.common)
        assertIs<UnresolvedDependencyResult>(configuration.incoming.resolutionResult.root.dependencies.single())
    }

    @Test
    fun portableLibraryCanServeBothDialects() {
        variant("shared", LuaAttributes.PORTABLE)
        for (target in LuaTarget.values()) {
            assertEquals(LuaAttributes.PORTABLE, selectedDialect(target))
        }
    }

    @Test
    fun exactDialectWinsOverPortableFallback() {
        variant("shared", LuaAttributes.PORTABLE)
        variant("game", "luau")
        variant("legacy", "5.1")
        variant("modern", "5.3")
        assertEquals("luau", selectedDialect(LuaTarget.LUAU))
        assertEquals("5.1", selectedDialect(LuaTarget.LUA_5_1))
        assertEquals("5.3", selectedDialect(LuaTarget.LUA_5_3))
    }

    @Test
    fun pucLuaCannotConsumeLuauOnlyLibrary() {
        variant("luauOnly", "luau")
        assertIs<UnresolvedDependencyResult>(resolve(LuaTarget.LUA_5_1))
        assertIs<UnresolvedDependencyResult>(resolve(LuaTarget.LUA_5_3))
    }
}
