/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.incremental

import org.jetbrains.kotlin.cli.pipeline.lua.LuaIncrementalDataProvider
import org.jetbrains.kotlin.cli.pipeline.lua.LuaIncrementalResultsConsumer
import org.jetbrains.kotlin.compilerRunner.OutputItemsCollectorImpl
import org.jetbrains.kotlin.incremental.js.IncrementalDataProvider
import org.jetbrains.kotlin.incremental.js.IncrementalDataProviderFromCache
import org.jetbrains.kotlin.incremental.storage.AbstractBasicMap
import org.jetbrains.kotlin.incremental.storage.SetExternalizer
import org.jetbrains.kotlin.incremental.storage.StringExternalizer
import org.jetbrains.kotlin.library.metadata.KlibMetadataSerializerProtocol
import java.io.File

class IncrementalLuaCachesManager(
    icContext: IncrementalCompilationContext,
    cachesRootDir: File,
) : IncrementalCachesManager<IncrementalLuaCache>(icContext, cachesRootDir) {
    override val platformCache = IncrementalLuaCache(cachesRootDir.resolve("lua").apply { mkdirs() }, icContext).apply { registerCache() }

    override fun recordCompilerPluginFilesCaches(outputItemsCollector: OutputItemsCollectorImpl) {
        super.recordCompilerPluginFilesCaches(outputItemsCollector)
        compilerPluginFilesCache.recordSourceFilesGeneratedByPlugins(outputItemsCollector.sourceFileGeneratedForPlugin)
    }
}

class IncrementalLuaCache(cachesDir: File, icContext: IncrementalCompilationContext) :
    IncrementalJsCache(cachesDir, icContext, KlibMetadataSerializerProtocol) {
    private val nativeTypes = registerMap(object : AbstractBasicMap<File, Set<String>>(
        "native-types".storageFile, icContext.fileDescriptorForSourceFiles, SetExternalizer(StringExternalizer), icContext
    ) {})

    override fun markDirty(removedAndCompiledSources: Collection<File>) {
        super.markDirty(removedAndCompiledSources)
        removedAndCompiledSources.forEach(nativeTypes::remove)
    }

    internal fun dataProvider(): LuaIncrementalDataProvider {
        val provider = IncrementalDataProviderFromCache(this)
        return object : LuaIncrementalDataProvider, IncrementalDataProvider by provider {
            override val compiledPackageParts = provider.compiledPackageParts
            override val nativeTypesByFile = compiledPackageParts.keys.associateWith {
                checkNotNull(nativeTypes[it]) { "Missing native requirements for $it" }
            }
        }
    }

    internal fun update(results: LuaIncrementalResultsConsumer, changes: ChangesCollector) {
        compareAndUpdate(results, changes)
        for ([file, types] in results.nativeTypesByFile) {
            nativeTypes[file] = types
        }
        clearCacheForRemovedClasses(changes)
    }
}
