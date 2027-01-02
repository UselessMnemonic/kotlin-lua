/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.generators.tests

import org.jetbrains.kotlin.generators.dsl.junit5.generateTestGroupSuiteWithJUnit5
import org.jetbrains.kotlin.lua.test.*

fun main(args: Array<String>) {
    generateTestGroupSuiteWithJUnit5(args) {
        testGroup(args[0], "plugins/plugin-sandbox/testData") {
            val runners = listOf(AbstractFirLua51SandboxTest::class.java, AbstractFirLua53SandboxTest::class.java, AbstractFirLuauSandboxTest::class.java)
            for (runner in runners) {
                testClass(runner) {
                    model("box", pattern = "^(topLevelCallables.*)\\.kt$")
                }
            }
        }
        testGroup(args[0], "compiler/testData") {
            for (runner in listOf(AbstractFirLua51BoxTest::class.java, AbstractFirLua53BoxTest::class.java, AbstractFirLuauBoxTest::class.java)) {
                testClass(runner) {
                    model("codegen/box", pattern = "^([^_](.+))\\.kt$", excludeDirs = listOf("compileKotlinAgainstKotlin"))
                    model("codegen/boxInline", pattern = "^([^_](.+))\\.kt$")
                }
            }
        }
    }
}
