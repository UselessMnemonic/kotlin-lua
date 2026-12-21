/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua

import org.jetbrains.kotlin.backend.common.LoadedKlibs
import org.jetbrains.kotlin.backend.common.diagnostics.SerializationErrors
import org.jetbrains.kotlin.backend.common.eliminateLibrariesWithDuplicatedUniqueNames
import org.jetbrains.kotlin.backend.common.reportLoadingProblemsIfAny
import org.jetbrains.kotlin.cli.report
import org.jetbrains.kotlin.config.CompilerConfiguration
import org.jetbrains.kotlin.config.zipFileSystemAccessor
import org.jetbrains.kotlin.library.KLIB_PROPERTY_BUILTINS_PLATFORM
import org.jetbrains.kotlin.library.components.ir
import org.jetbrains.kotlin.library.impl.BuiltInsPlatform
import org.jetbrains.kotlin.library.loader.KlibLoader
import org.jetbrains.kotlin.lua.config.libraries

/** Only common metadata is supported until Kotlin/Lua has a platform KLIB format. */
fun loadLuaKlibs(configuration: CompilerConfiguration): LoadedKlibs {
    val result = KlibLoader {
        libraryPaths(configuration.libraries)
        configuration.zipFileSystemAccessor?.let { zipFileSystemAccessor(it) }
    }.load()
        .apply { reportLoadingProblemsIfAny(configuration, allAsErrors = true) }
        .eliminateLibrariesWithDuplicatedUniqueNames(configuration)

    for (library in result.librariesStdlibFirst) {
        // Common metadata normally omits the platform marker. Reject unknown markers too.
        val platform = library.manifestProperties.getProperty(KLIB_PROPERTY_BUILTINS_PLATFORM)
        if (library.ir != null || platform != null && platform != BuiltInsPlatform.COMMON.name) {
            configuration.report(SerializationErrors.KLIB_LOADING_ERROR, "Expected a common metadata library: ${library.path}")
        }
    }
    return LoadedKlibs(all = result.librariesStdlibFirst)
}
