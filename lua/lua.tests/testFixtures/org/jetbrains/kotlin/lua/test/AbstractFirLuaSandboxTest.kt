/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.lua.test

import org.jetbrains.kotlin.codegen.forTestCompile.ForTestCompileRuntime.pluginSandboxJarForTests
import org.jetbrains.kotlin.lua.config.LuaTarget
import org.jetbrains.kotlin.test.services.TestServices
import org.jetbrains.kotlin.test.services.getOrCreateTempDirectory
import java.io.File

abstract class AbstractFirLuaSandboxTest(target: LuaTarget) : AbstractFirLuaBoxTest(target) {
    internal override fun createFacade(services: TestServices): LuaCliFacade {
        val annotations = services.getOrCreateTempDirectory("lua").resolve("annotations.klib")
        compileLuaTest(
            listOf(
                "-lua-target", target.description,
                "-libraries", target.testLibraries().joinToString(File.pathSeparator),
                "-output", annotations.path,
                "plugins/plugin-sandbox/plugin-annotations/src/commonMain/kotlin",
            ),
            annotations,
        )
        return LuaCliFacade(services, target, listOf(pluginSandboxJarForTests()), listOf(annotations))
    }
}

abstract class AbstractFirLua51SandboxTest : AbstractFirLuaSandboxTest(LuaTarget.LUA_5_1)
abstract class AbstractFirLua53SandboxTest : AbstractFirLuaSandboxTest(LuaTarget.LUA_5_3)
abstract class AbstractFirLuauSandboxTest : AbstractFirLuaSandboxTest(LuaTarget.LUAU)
