/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.gradle.dsl

import org.gradle.testfixtures.ProjectBuilder
import org.jetbrains.kotlin.cli.common.arguments.K2LuaCompilerArguments
import org.jetbrains.kotlin.cli.common.arguments.parseCommandLineArguments
import org.jetbrains.kotlin.compilerRunner.toArgumentStrings
import org.jetbrains.kotlin.gradle.utils.newInstance
import org.jetbrains.kotlin.lua.config.LuaTarget as CompilerLuaTarget
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LuaCompilerOptionsTest {
    private val options: KotlinLuaCompilerOptions = ProjectBuilder.builder().build().objects.newInstance<KotlinLuaCompilerOptionsDefault>()

    private fun arguments() = K2LuaCompilerArguments().also {
        KotlinLuaCompilerOptionsHelper.fillCompilerArguments(options, it)
    }

    @Test
    fun unconfiguredDialectStaysAbsent() {
        assertNull(options.luaTarget.orNull)
        assertNull(arguments().luaTarget)
        assertNull(parseCommandLineArguments<K2LuaCompilerArguments>(arguments().toArgumentStrings()).luaTarget)
    }

    @Test
    fun typedOptionsMatchCliArguments() {
        assertEquals(CompilerLuaTarget.values().map { it.description }, LuaTarget.values().map { it.target })
        for (target in LuaTarget.values()) {
            options.luaTarget.set(target)
            val translated = arguments().toArgumentStrings()
            val cli = parseCommandLineArguments<K2LuaCompilerArguments>(translated)
            assertEquals(target.target, cli.luaTarget)
            assertEquals(CompilerLuaTarget.valueOf(target.name), CompilerLuaTarget.fromString(cli.luaTarget!!))
        }
    }
}
