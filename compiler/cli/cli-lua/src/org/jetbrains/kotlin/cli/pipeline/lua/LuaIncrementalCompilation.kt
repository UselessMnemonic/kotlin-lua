/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.cli.pipeline.lua

import org.jetbrains.kotlin.backend.common.serialization.KotlinFileSerializedData
import org.jetbrains.kotlin.incremental.js.IncrementalDataProvider
import org.jetbrains.kotlin.incremental.js.IncrementalResultsConsumer
import org.jetbrains.kotlin.incremental.js.IncrementalResultsConsumerImpl
import org.jetbrains.kotlin.name.CallableId
import java.io.File

/** Private bodies can contribute native requirements that are absent from package metadata. */
interface LuaIncrementalDataProvider : IncrementalDataProvider {
    val nativeTypesByFile: Map<File, Set<String>>
}

class LuaIncrementalResultsConsumer : IncrementalResultsConsumerImpl() {
    val nativeTypesByFile: Map<File, Set<String>>
        field = hashMapOf<File, Set<String>>()

    internal fun processNativeTypes(file: File, types: Set<String>) {
        nativeTypesByFile[file] = types
    }
}

internal fun IncrementalResultsConsumer.processCompiledFile(file: File, data: KotlinFileSerializedData, inlineIds: List<CallableId>) {
    processPackagePart(file, data.metadata)
    with(requireNotNull(data.irData)) {
        processIrFile(file, fileData, types, signatures, strings, declarations, bodies, fqName.toByteArray(), debugInfo, fileEntries)
    }
    data.irInlineData?.run {
        processIrInlineFile(file, fileData, types, signatures, strings, declarations, bodies, fqName.toByteArray(), debugInfo, fileEntries)
    }
    processIrInlineIds(file, inlineIds)
}
