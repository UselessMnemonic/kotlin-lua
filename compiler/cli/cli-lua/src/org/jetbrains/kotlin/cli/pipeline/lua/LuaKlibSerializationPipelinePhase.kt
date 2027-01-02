/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.cli.pipeline.lua

import org.jetbrains.kotlin.backend.common.klibAbiVersionForManifest
import org.jetbrains.kotlin.backend.common.serialization.IrSerializationSettings
import org.jetbrains.kotlin.backend.common.serialization.serializeModuleIntoKlib
import org.jetbrains.kotlin.cli.CliDiagnostics.COMPILER_ARGUMENTS_ERROR
import org.jetbrains.kotlin.cli.common.diagnosticsCollector
import org.jetbrains.kotlin.cli.pipeline.CheckCompilationErrors
import org.jetbrains.kotlin.cli.pipeline.PipelinePhase
import org.jetbrains.kotlin.cli.report
import org.jetbrains.kotlin.config.KotlinCompilerVersion
import org.jetbrains.kotlin.config.incrementalCompilation
import org.jetbrains.kotlin.config.languageVersionSettings
import org.jetbrains.kotlin.config.moduleName
import org.jetbrains.kotlin.config.perfManager
import org.jetbrains.kotlin.fir.pipeline.Fir2KlibMetadataSerializer
import org.jetbrains.kotlin.ir.KtDiagnosticReporterWithImplicitIrBasedContext
import org.jetbrains.kotlin.ir.backend.js.shouldGoToNextIcRound
import org.jetbrains.kotlin.ir.backend.lua.KLIB_PROPERTY_LUA_NATIVE_TYPES
import org.jetbrains.kotlin.ir.backend.lua.LuaIrModuleSerializer
import org.jetbrains.kotlin.ir.backend.lua.requiredLuaNativeTypes
import org.jetbrains.kotlin.js.config.incrementalDataProvider
import org.jetbrains.kotlin.js.config.incrementalResultsConsumer
import org.jetbrains.kotlin.library.KlibFormat
import org.jetbrains.kotlin.library.KotlinLibraryVersioning
import org.jetbrains.kotlin.library.impl.BuiltInsPlatform
import org.jetbrains.kotlin.library.loadSizeInfo
import org.jetbrains.kotlin.library.metadata.metadataFlags
import org.jetbrains.kotlin.library.writer.KlibWriter
import org.jetbrains.kotlin.library.writer.includeIr
import org.jetbrains.kotlin.library.writer.includeMetadata
import org.jetbrains.kotlin.lua.config.outputFile
import org.jetbrains.kotlin.util.PhaseType
import org.jetbrains.kotlin.util.metadataVersion
import org.jetbrains.kotlin.util.tryMeasurePhaseTime
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

internal object LuaKlibSerializationPipelinePhase : PipelinePhase<LuaFir2IrPipelineArtifact, LuaFir2IrPipelineArtifact>(
    name = "LuaKlibSerializationPipelinePhase",
    postActions = setOf(CheckCompilationErrors.CheckDiagnosticCollector),
) {
    override fun executePhase(input: LuaFir2IrPipelineArtifact): LuaFir2IrPipelineArtifact? {
        val (result, frontendOutput, configuration) = input
        val output = File(requireNotNull(configuration.outputFile)).absoluteFile
        if (output.isDirectory || output.nameWithoutExtension.isBlank()) {
            configuration.report(COMPILER_ARGUMENTS_ERROR, "Invalid Kotlin/Lua library output: $output")
            return null
        }
        val metadataSerializer = Fir2KlibMetadataSerializer(
            configuration, frontendOutput.outputs, fir2IrActualizedResult = result, produceHeaderKlib = false,
        )
        // Let the runner expand the dirty set before replacing the previous KLIB.
        if (configuration.incrementalCompilation && shouldGoToNextIcRound(configuration) { metadataSerializer }) return null

        val consumer = configuration.incrementalResultsConsumer
        val nativeTypes = buildSet {
            if (input.cleanFiles.isNotEmpty()) {
                requireNotNull(consumer) { "Partial KLIB compilation requires an incremental results consumer" }
                val provider = configuration.incrementalDataProvider
                require(provider is LuaIncrementalDataProvider) { "Missing native requirements for cached Lua files" }
                for (file in input.cleanFiles) addAll(provider.nativeTypesByFile.getValue(File(requireNotNull(file.path))))
            }
            for (file in result.irModuleFragment.files) {
                val types = file.requiredLuaNativeTypes()
                addAll(types)
                (consumer as? LuaIncrementalResultsConsumer)?.processNativeTypes(File(file.fileEntry.name), types)
            }
        }
        val serialized = configuration.perfManager.tryMeasurePhaseTime(PhaseType.IrSerialization) {
            serializeModuleIntoKlib(
                moduleName = result.irModuleFragment.name.asString(),
                irModuleFragment = result.irModuleFragment,
                configuration = configuration,
                diagnosticReporter = KtDiagnosticReporterWithImplicitIrBasedContext(
                    configuration.diagnosticsCollector, configuration.languageVersionSettings
                ),
                cleanFiles = input.cleanFiles,
                dependencies = input.libraries,
                createModuleSerializer = { LuaIrModuleSerializer(IrSerializationSettings(configuration), it, result.irBuiltIns) },
                metadataSerializer = metadataSerializer,
                processCompiledFileData = consumer?.let { it::processCompiledFile },
            )
        }
        if (configuration.diagnosticsCollector.hasErrors) return null
        val versions = KotlinLibraryVersioning(
            compilerVersion = KotlinCompilerVersion.VERSION,
            abiVersion = configuration.klibAbiVersionForManifest(),
            metadataVersion = configuration.metadataVersion(),
        )
        val writer = KlibWriter {
            format(KlibFormat.ZipArchive)
            manifest {
                moduleName(requireNotNull(configuration.moduleName))
                versions(versions)
                platformAndTargets(BuiltInsPlatform.LUA)
                metadataFlags(configuration.languageVersionSettings)
                if (nativeTypes.isNotEmpty()) {
                    customProperties { setProperty(KLIB_PROPERTY_LUA_NATIVE_TYPES, nativeTypes.sorted().joinToString(" ")) }
                }
            }
            includeMetadata(serialized.serializedMetadata)
            includeIr(requireNotNull(serialized.serializedIr))
        }
        try {
            val directory = Files.createDirectories(output.parentFile.toPath())
            val temporary = Files.createTempFile(directory, ".kotlinc-lua-", ".klib")
            try {
                configuration.perfManager.tryMeasurePhaseTime(PhaseType.KlibWriting) {
                    writer.writeTo(temporary)
                }
                Files.move(temporary, output.toPath(), StandardCopyOption.REPLACE_EXISTING)
            } finally {
                Files.deleteIfExists(temporary)
            }
        } catch (e: IOException) {
            configuration.report(COMPILER_ARGUMENTS_ERROR, "Cannot write Kotlin/Lua library $output: ${e.message}")
            return null
        }
        configuration.perfManager?.takeIf { it.detailedPerf }?.let { manager ->
            loadSizeInfo(output.toPath())?.let { manager.registerKlibElementStats(it.flatten()) }
        }
        return input
    }
}
