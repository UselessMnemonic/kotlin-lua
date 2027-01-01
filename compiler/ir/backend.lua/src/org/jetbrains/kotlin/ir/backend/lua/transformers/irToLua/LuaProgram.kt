/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.transformers.irToLua

import org.jetbrains.kotlin.js.artifacts.CachedTestFunctionsWithTheirPackage
import org.jetbrains.kotlin.js.artifacts.JsArtifactProducer
import org.jetbrains.kotlin.js.artifacts.JsArtifactProducer.ArtifactModules
import org.jetbrains.kotlin.js.artifacts.PerFileGenerator
import org.jetbrains.kotlin.js.config.JsGenerationGranularity
import org.jetbrains.kotlin.lua.ast.*
import org.jetbrains.kotlin.lua.config.LuaTarget
import java.util.Collections
import java.util.IdentityHashMap

internal class LuaFile(val packageName: String, val name: String, val definitions: List<LuaStatement>)
internal class LuaModule(val name: String, val files: List<LuaFile>)
class LuaOutput(val name: String, val code: String)

private val LuaStatement.localName: LuaName?
    get() = when (this) {
        is LuaLocalVariable -> name
        // The declaration already reserved a local for forward definitions.
        is LuaLocalFunction -> if (forwardDeclared) null else name
        else -> null
    }

private class Artifact(val name: String, val files: List<LuaFile>)
private typealias Artifacts = ArtifactModules<Artifact>

/** As in Kotlin/JS, dependencies precede the main module. Names are logical IDs, never loader paths. */
private object LuaArtifactProducer : JsArtifactProducer<LuaModule, LuaFile, Artifact, Nothing> {
    override fun singleModuleToArtifact(module: LuaModule, mainModule: LuaModule): Artifact =
        Artifact(module.name, module.files)

    override fun makePerFileGenerator(mainModule: LuaModule): PerFileGenerator<LuaModule, LuaFile, Artifacts, Nothing> =
        object : PerFileGenerator<LuaModule, LuaFile, Artifacts, Nothing> {
            override val mainModuleName = mainModule.name
            override val LuaModule.isMain get() = this === mainModule
            override val LuaModule.fileList get() = files
            override val Artifacts.artifactName get() = this.mainModule.name
            override val Artifacts.packageFqn get() = this.mainModule.files.first().packageName

            // The linker owns the entry point and public table. Individual files install private definitions.
            override val Artifacts.hasEffect get() = false
            override val Artifacts.hasExport get() = false
            override val Artifacts.mainFunction: String? get() = null
            override fun Artifacts.takeTestEnvironmentOwnership(): Nothing? = null
            override val Nothing.testFunctionTag: String get() = this
            override val Nothing.suiteFunctionTag: String get() = this

            override fun LuaModule.generateProxyArtifact(
                mainFunctionTag: String?,
                suiteFunctionTag: String?,
                testFunctions: CachedTestFunctionsWithTheirPackage,
                moduleNameForEffects: String?,
            ): Artifacts? = null

            override fun LuaFile.generateArtifact(module: LuaModule): Artifacts =
                Artifacts(Artifact("${module.name}/$packageName/$name", listOf(this)))

            override fun List<Artifacts>.merge(): Artifacts =
                Artifacts(Artifact(first().artifactName, flatMap { it.mainModule.files }))
        }
}

/**
 * One link, independent of packaging. Whole-program emission preserves the original
 * dependency order. Split artifacts install complete definitions into one private table.
 * Run them once in order with the same table, before exposing any values to native code.
 */
class LuaProgram internal constructor(
    private val target: LuaTarget,
    private val setup: List<LuaStatement>,
    private val statements: List<LuaStatement>,
    private val modules: List<LuaModule>,
    private val entry: LuaBlock,
    private val passScriptArguments: Boolean,
    private val coroutineBindings: LuaBindings,
    private val integerWidth: Int?,
    private val luaLongAsNumber: Boolean,
    private val luaStrongNumberCheck: Boolean,
) {
    private companion object {
        const val MAX_LOCALS = 200
    }

    private fun output(name: String, code: String): LuaOutput {
        if (integerWidth == null) return LuaOutput(name, code)
        val header = "-- Kotlin/Lua integer-width=$integerWidth long-as-number=$luaLongAsNumber strong-number-check=$luaStrongNumberCheck"
        return LuaOutput(name, "$header\n$code")
    }

    fun generate(granularity: JsGenerationGranularity): List<LuaOutput> {
        val artifacts = LuaArtifactProducer.generateArtifacts(modules, granularity)
        val block = LuaBlock(setup + statements)
        val names = block.statements.mapNotNull { it.localName }
        if (granularity == JsGenerationGranularity.WHOLE_PROGRAM && names.size <= MAX_LOCALS) {
            val program = LuaBlock(block.statements + entry.statements, entry.returnStatement)
            return listOf(output(artifacts.last().name, LuaPrinter(target, coroutineBindings).print(program)))
        }

        val chunk = LuaName("chunk")
        val printer = LuaPrinter(target, LuaBindings(coroutineBindings).apply { bind(chunk, names) })
        if (granularity == JsGenerationGranularity.WHOLE_PROGRAM) {
            // Keep the original initialization order and one output file. As for split output,
            // a single private table can hold the bindings that would exhaust the VM's locals.
            val body = listOf(LuaLocalVariable(chunk, LuaEmptyTable)) + block.statements + entry.statements
            return listOf(output(artifacts.last().name, printer.print(LuaBlock(body, entry.returnStatement))))
        }

        val definitions = Collections.newSetFromMap(IdentityHashMap<LuaStatement, Boolean>())
        for (artifact in artifacts) {
            for (file in artifact.files) definitions.addAll(file.definitions)
        }
        // A fresh table already has nil entries for forward declarations. Install
        // inherited method aliases only after all their implementations exist.
        val finish = statements.filterNot { it in definitions || it is LuaLocalVariable }

        return artifacts.mapIndexed { index, artifact ->
            val body = buildList {
                if (integerWidth != null) {
                    // A split program has one private chunk table. Check the calling
                    // convention before loading definitions from another artifact.
                    val key = LuaIndex(LuaName("chunk"), LuaStringLiteral("Kotlin/Lua numeric ABI".encodeToByteArray()))
                    val abi = LuaStringLiteral("$integerWidth:$luaLongAsNumber".encodeToByteArray())
                    if (index == 0) {
                        add(LuaIndexAssignment(key, abi))
                    } else {
                        val message = LuaStringLiteral("Incompatible Kotlin/Lua numeric ABI.".encodeToByteArray())
                        val error = LuaCallStatement(LuaCall(LuaName("error"), listOf(message)))
                        add(LuaIf(LuaBinaryOperation(LuaBinaryOperator.NEQ, key, abi), LuaBlock(listOf(error))))
                    }
                }
                if (index == 0) addAll(setup)
                for (file in artifact.files) addAll(file.definitions)
                if (index == artifacts.lastIndex) {
                    addAll(finish)
                    addAll(entry.statements)
                }
            }
            val result = if (index == artifacts.lastIndex) entry.returnStatement else null
            val code = printer.print(LuaBlock(body, result)).trimEnd().prependIndent("    ")
            val parameters = if (index == artifacts.lastIndex && passScriptArguments) "chunk, ..." else "chunk"
            output(artifact.name, "return function($parameters)\n$code\nend\n")
        }
    }
}
