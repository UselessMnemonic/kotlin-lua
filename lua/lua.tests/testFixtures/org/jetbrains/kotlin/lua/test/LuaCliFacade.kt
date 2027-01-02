/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.lua.test

import org.jetbrains.kotlin.cli.common.ExitCode
import org.jetbrains.kotlin.cli.lua.K2LuaCompiler
import org.jetbrains.kotlin.lua.config.LuaTarget
import org.jetbrains.kotlin.test.directives.LanguageSettingsDirectives.LANGUAGE
import org.jetbrains.kotlin.test.directives.LanguageSettingsDirectives.OPT_IN
import org.jetbrains.kotlin.test.directives.isApplicableTo
import org.jetbrains.kotlin.test.model.*
import org.jetbrains.kotlin.test.services.*
import org.jetbrains.kotlin.test.services.sourceProviders.MainFunctionForBlackBoxTestsSourceProvider.Companion.containsBoxMethod
import org.junit.jupiter.api.Assertions.assertEquals
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.PrintStream

internal class LuaArtifact(val file: File, val isExecutable: Boolean) : ResultingArtifact.Binary<LuaArtifact>() {
    object Kind : ArtifactKind<LuaArtifact>("Lua", CompilationStage.FIRST)
    override val kind get() = Kind
}

private val MAIN_FUNCTION = Regex("""(?m)^(?:(?:public|private|internal|suspend|inline)\s+)*fun\s+main\s*\(\s*\)""")

/** Run the production pipeline, passing compiled dependencies as KLIBs. */
internal class LuaCliFacade(
    private val testServices: TestServices,
    private val target: LuaTarget,
    private val plugins: List<File> = emptyList(),
    private val additionalLibraries: List<File> = emptyList(),
) :
    AbstractTestFacade<ResultingArtifact.Source, LuaArtifact>() {
    override val inputKind get() = SourcesKind
    override val outputKind get() = LuaArtifact.Kind
    override fun shouldTransform(module: TestModule) = module.isLeafModuleInMppGraph(testServices)

    override fun transform(module: TestModule, inputArtifact: ResultingArtifact.Source): LuaArtifact {
        val fragments = module.transitiveDependsOnDependencies(includeSelf = true, reverseOrder = true)
        val sources = fragments.associateWith { it.files }
        val files = sources.values.flatten()
        val executable = files.any { !it.isAdditional && containsBoxMethod(it.originalContent) }
        val extension = if (executable) "lua" else "klib"
        val output = testServices.getOrCreateTempDirectory("lua").resolve("${module.name}.$extension")
        val libraries = buildList {
            addAll(target.testLibraries())
            addAll(additionalLibraries)
            module.transitiveRegularDependencies(reverseOrder = true).mapTo(this, ::libraryFile)
        }
        // A fixture can exercise its own main via box(). Only the launcher should be an entry point.
        if (executable && files.any { !it.isAdditional && MAIN_FUNCTION.containsMatchIn(it.originalContent) }) {
            val launcher = files.single { it.isAdditional && MAIN_FUNCTION.containsMatchIn(it.originalContent) }
            val library = output.resolveSibling("${module.name}-fixture.klib")
            compile(module, sources.mapValues { it.value - launcher }, libraries, library)
            compile(module, mapOf(module to listOf(launcher)), libraries + library, output)
        } else {
            compile(module, sources, libraries, output)
        }
        return LuaArtifact(output, executable)
    }

    private fun libraryFile(module: TestModule): File {
        val artifact = testServices.artifactsProvider.getArtifact(module, LuaArtifact.Kind)
        require(!artifact.isExecutable) { "Cannot depend on an executable module" }
        return artifact.file
    }

    private fun compile(module: TestModule, sources: Map<TestModule, List<TestFile>>, libraries: List<File>, output: File) {
        val friends = module.transitiveFriendDependencies(reverseOrder = true).map(::libraryFile)
        val args = buildList {
            add("-lua-target")
            add(target.description)
            add("-libraries")
            add((libraries + friends).distinct().joinToString(File.pathSeparator))
            if (friends.isNotEmpty()) add("-Xfriend-modules=" + friends.joinToString(File.pathSeparator))
            add("-Xverify-ir=error")
            for (plugin in plugins) add("-Xplugin=${plugin.path}")
            // Use the same checker selection as CompilerConfigurationProviderImpl.
            val disabled = IrCheckersDisabledByTestDirectives.filterKeys { it.isApplicableTo(module, testServices) }.values
            val enabled = IrCheckersEnabledByTestDirectives.filterKeys { it in module.directives }.values
            if (disabled.isNotEmpty()) add("-Xdisable-ir-checkers=" + disabled.joinToString(","))
            if (enabled.isNotEmpty()) add("-Xenable-additional-ir-checkers=" + enabled.joinToString(","))
            // Exercise Kotlin bounds and division exceptions without changing production defaults.
            add("-Xlua-enable-array-range-checks")
            add("-Xinteger-division-check")
            add("-Xallow-kotlin-package")
            for (feature in module.directives[LANGUAGE].flatMap { it.split(' ') }.filter { it.isNotBlank() }) {
                add("-XXLanguage:$feature")
            }
            for (annotation in module.directives[OPT_IN]) add("-opt-in=$annotation")
            add("-output")
            add(output.path)
            if (sources.size > 1) {
                add("-Xmulti-platform")
                add("-Xfragments=" + sources.keys.joinToString(",") { it.name })
            }
            for ([fragment, files] in sources) {
                if (sources.size > 1) {
                    for (dependency in fragment.dependsOnDependencies) {
                        add("-Xfragment-refines=${fragment.name}:${dependency.dependencyModule.name}")
                    }
                }
                for (file in files) {
                    require(file.name.endsWith(".kt")) { "Unsupported Lua test source: $file" }
                    val path = testServices.sourceFileProvider.getOrCreateRealFileForSourceFile(file).path
                    if (sources.size > 1) add("-Xfragment-sources=${fragment.name}:$path")
                    add(path)
                }
            }
        }
        compileLuaTest(args, output)
    }
}

internal fun LuaTarget.testLibraries(): List<File> {
    val platform = if (this == LuaTarget.LUAU) "luau" else "lua"
    return requireNotNull(System.getProperty("lua.test.libraries.$platform")).split(File.pathSeparatorChar).map(::File)
}

internal fun compileLuaTest(args: List<String>, output: File) {
    val messages = ByteArrayOutputStream()
    val result = PrintStream(messages).use { K2LuaCompiler().exec(it, *args.toTypedArray()) }
    assertEquals(ExitCode.OK, result, messages.toString())
    check(output.isFile) { "Missing compiler output: $output" }
}
