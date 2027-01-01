/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.lua.test

import com.intellij.openapi.util.Disposer
import org.jetbrains.kotlin.CoreEnvironmentDeprecation
import org.jetbrains.kotlin.cli.common.disposeRootInWriteAction
import org.jetbrains.kotlin.cli.create
import org.jetbrains.kotlin.cli.jvm.compiler.EnvironmentConfigFiles
import org.jetbrains.kotlin.cli.jvm.compiler.KotlinCoreEnvironment
import org.jetbrains.kotlin.config.CompilerConfiguration
import org.jetbrains.kotlin.lua.config.LuaTarget
import org.jetbrains.kotlin.psi.KtClass
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtPsiFactory
import java.io.File

fun runLuaStdlibTests(target: LuaTarget, directory: File, sources: List<File>) {
    val launcher = directory.resolve("Launcher.kt")
    launcher.writeText(createLauncher(sources))
    val output = directory.resolve("tests.lua")
    val args = buildList {
        add("-lua-target")
        add(target.description)
        add("-libraries")
        add(target.testLibraries().joinToString(File.pathSeparator))
        add("-Xverify-ir=error")
        add("-Xlua-enable-array-range-checks")
        add("-Xinteger-division-check")
        add("-output")
        add(output.path)
        add(launcher.path)
        sources.mapTo(this) { it.path }
    }
    compileLuaTest(args, output)
    runLuaTest(target, output)
}

// Only simple, independent kotlin.test methods are supported until the backend generates test suites.
@OptIn(CoreEnvironmentDeprecation::class)
private fun createLauncher(sources: List<File>): String {
    val disposable = Disposer.newDisposable()
    try {
        val environment = KotlinCoreEnvironment.createForParallelTests(
            disposable, CompilerConfiguration.create(), EnvironmentConfigFiles.LUA_CONFIG_FILES,
        )
        val factory = KtPsiFactory(environment.project)
        return buildString {
            appendLine("fun main() {")
            for (source in sources) {
                val file = factory.createFile(source.name, source.readText())
                val suite = file.declarations.filterIsInstance<KtClass>().single { it.name == source.nameWithoutExtension }
                val methods = suite.declarations.filterIsInstance<KtNamedFunction>()
                val tests = methods.filter { method -> method.annotationEntries.any { it.shortName?.asString() == "Test" } }
                check(tests.isNotEmpty()) { "No tests found in $source" }
                check(suite.annotationEntries.isEmpty() && methods.all { it.annotationEntries.all { it.shortName?.asString() == "Test" } }) {
                    "Unsupported suite or method annotations in $source"
                }
                for (test in tests) {
                    val name = requireNotNull(test.name)
                    appendLine("    println(\"${suite.fqName}.$name\")")
                    appendLine("    ${suite.fqName}().`$name`()")
                }
            }
            appendLine("    println(\"OK\")")
            appendLine("}")
        }
    } finally {
        disposeRootInWriteAction(disposable)
    }
}
