/*
 * Copyright 2010-2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.buildtools.api.lua

import org.jetbrains.kotlin.buildtools.api.ExperimentalBuildToolsApi
import org.jetbrains.kotlin.buildtools.api.KotlinToolchains
import org.jetbrains.kotlin.buildtools.api.getToolchain
import org.jetbrains.kotlin.buildtools.api.lua.operations.LuaLinkingOperation
import org.jetbrains.kotlin.buildtools.api.lua.operations.LuaKlibCompilationOperation
import java.nio.file.Path
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract

/**
 * Allows creating operations that can be used for performing Kotlin/Lua compilations.
 *
 * This interface is not intended to be implemented by the API consumers.
 *
 * Obtain an instance of this interface from [org.jetbrains.kotlin.buildtools.api.KotlinToolchains.lua].
 *
 * @since 2.5.0
 */
@ExperimentalBuildToolsApi
public interface LuaPlatformToolchain : KotlinToolchains.Toolchain {
    /**
     * Creates a builder for an operation for producing the final output from a klib file
     *
     * @param klib the input klib file to link
     * @param destination output .lua or .luau file
     */
    public fun luaLinkingOperationBuilder(klib: Path, destination: Path): LuaLinkingOperation.Builder

    /**
     * Creates a builder for an operation for compiling Kotlin sources into a klib.
     *
     * @param sources all sources of the compilation unit
     * @param destination output .klib file
     *
     */
    public fun luaKlibCompilationOperationBuilder(sources: List<Path>, destination: Path): LuaKlibCompilationOperation.Builder

    public companion object {
        /**
         * Gets a [LuaPlatformToolchain] instance from [KotlinToolchains].
         *
         * Equivalent to `kotlinToolchains.getToolchain<LuaPlatformToolchain>()`
         */
        @JvmStatic
        @get:JvmName("from")
        public inline val KotlinToolchains.lua: LuaPlatformToolchain get() = getToolchain<LuaPlatformToolchain>()
    }
}

/**
 * Convenience function for creating a [LuaLinkingOperation] with options configured by [builderAction].
 *
 * @return an immutable `LuaLinkingOperation`.
 * @see LuaPlatformToolchain.luaLinkingOperationBuilder
 */
@OptIn(ExperimentalContracts::class)
@ExperimentalBuildToolsApi
public inline fun LuaPlatformToolchain.luaLinkingOperation(
    klib: Path,
    destination: Path,
    builderAction: LuaLinkingOperation.Builder.() -> Unit = {},
): LuaLinkingOperation {
    contract {
        callsInPlace(builderAction, InvocationKind.EXACTLY_ONCE)
    }
    return luaLinkingOperationBuilder(klib, destination).apply(builderAction).build()
}

/**
 * Convenience function for creating a [LuaKlibCompilationOperation] with options configured by [builderAction].
 *
 * @return an immutable `LuaKlibCompilationOperation`.
 * @see LuaPlatformToolchain.luaKlibCompilationOperationBuilder
 */
@OptIn(ExperimentalContracts::class)
@ExperimentalBuildToolsApi
public inline fun LuaPlatformToolchain.luaKlibCompilationOperation(
    sources: List<Path>,
    destinationKlib: Path,
    builderAction: LuaKlibCompilationOperation.Builder.() -> Unit = {},
): LuaKlibCompilationOperation {
    contract {
        callsInPlace(builderAction, InvocationKind.EXACTLY_ONCE)
    }
    return luaKlibCompilationOperationBuilder(sources, destinationKlib).apply(builderAction).build()
}
