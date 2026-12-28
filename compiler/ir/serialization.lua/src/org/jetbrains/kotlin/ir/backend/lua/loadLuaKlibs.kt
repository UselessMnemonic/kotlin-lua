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
import org.jetbrains.kotlin.library.KotlinAbiVersion
import org.jetbrains.kotlin.library.components.ir
import org.jetbrains.kotlin.library.impl.BuiltInsPlatform
import org.jetbrains.kotlin.library.loader.KlibLoader
import org.jetbrains.kotlin.lua.config.libraries
import org.jetbrains.kotlin.lua.config.luaTarget

/** A Lua KLIB carries IR. Common metadata supplies only frontend declarations. */
fun loadLuaKlibs(configuration: CompilerConfiguration): LoadedKlibs {
    val result = KlibLoader {
        libraryPaths(configuration.libraries)
        minPermittedAbiVersion(KotlinAbiVersion.FIRST_SUPPORTED, KotlinAbiVersion.FIRST_SUPPORTED_COMPILER_VERSION)
        maxPermittedAbiVersion(KotlinAbiVersion.CURRENT)
        configuration.zipFileSystemAccessor?.let { zipFileSystemAccessor(it) }
    }.load()
        .apply { reportLoadingProblemsIfAny(configuration, allAsErrors = true) }
        .eliminateLibrariesWithDuplicatedUniqueNames(configuration)

    for (library in result.librariesStdlibFirst) {
        // Common metadata normally omits the platform marker. Reject unknown markers too.
        val platform = library.manifestProperties.getProperty(KLIB_PROPERTY_BUILTINS_PLATFORM)
        val problem = when (platform) {
            null, BuiltInsPlatform.COMMON.name -> if (library.ir != null) "Common metadata cannot contain IR" else continue
            BuiltInsPlatform.LUA.name -> {
                val target = requireNotNull(configuration.luaTarget)
                val unsupported = library.manifestProperties.getProperty(KLIB_PROPERTY_LUA_NATIVE_TYPES)
                    ?.split(' ').orEmpty().filterNot(target::supportsNativeTag)
                when {
                    library.ir == null -> "Lua KLIB has no IR"
                    unsupported.isNotEmpty() -> "unsupported native Lua types for -lua-target ${target.description}: ${unsupported.joinToString()}"
                    else -> continue
                }
            }
            else -> "Expected a common metadata library or Lua KLIB, found $platform"
        }
        configuration.report(SerializationErrors.KLIB_LOADING_ERROR, "$problem: ${library.path}")
    }
    if (result.librariesStdlibFirst.none { it.ir == null }) {
        configuration.report(SerializationErrors.KLIB_LOADING_ERROR, "Specify the common standard library metadata with -libraries")
    }
    // Prefer platform implementations over common declarations regardless of -libraries order.
    return LoadedKlibs(all = result.librariesStdlibFirst.sortedBy { it.ir == null })
}
