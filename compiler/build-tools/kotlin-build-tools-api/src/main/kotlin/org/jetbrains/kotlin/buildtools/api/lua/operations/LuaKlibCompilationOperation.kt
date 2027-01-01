/*
 * Copyright 2010-2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.buildtools.api.lua.operations

import org.jetbrains.kotlin.buildtools.api.BaseCompilationOperation
import org.jetbrains.kotlin.buildtools.api.CancellableBuildOperation
import org.jetbrains.kotlin.buildtools.api.CompilationResult
import org.jetbrains.kotlin.buildtools.api.ExperimentalBuildToolsApi
import org.jetbrains.kotlin.buildtools.api.KotlinReleaseVersion
import org.jetbrains.kotlin.buildtools.api.arguments.ExperimentalCompilerArgument
import org.jetbrains.kotlin.buildtools.api.arguments.LuaCompilerKlibArguments
import org.jetbrains.kotlin.buildtools.api.internal.BaseOption
import org.jetbrains.kotlin.buildtools.api.lua.LuaPlatformToolchain
import java.nio.file.Path

/**
 * Compiles Kotlin sources into a packed Kotlin/Lua KLIB.
 *
 * This interface is not intended to be implemented by the API consumers.
 *
 * Obtain an instance of this interface from [LuaPlatformToolchain.luaKlibCompilationOperationBuilder].
 *
 * @since 2.5.0
 */
@ExperimentalBuildToolsApi
public interface LuaKlibCompilationOperation : BaseCompilationOperation, CancellableBuildOperation<CompilationResult> {

    /**
     * The Kotlin source files.
     */
    public val sources: List<Path>

    /**
     * The output .klib file.
     */
    public val destination: Path

    /**
     * Get the value for option specified by [key] if it was previously [set] or if it has a default value.
     *
     * @return the previously set value for an option
     * @throws IllegalStateException if the option was not set and has no default value
     */
    public operator fun <V> get(key: Option<V>): V

    @OptIn(ExperimentalCompilerArgument::class)
    public val compilerArguments: LuaCompilerKlibArguments

    /**
     * A builder for configuring and instantiating the [LuaKlibCompilationOperation].
     */
    public interface Builder : BaseCompilationOperation.Builder {
        /**
         * Kotlin compiler configurable options for Lua KLIB compilation.
         */
        @OptIn(ExperimentalCompilerArgument::class)
        public override val compilerArguments: LuaCompilerKlibArguments.Builder

        /**
         * The Kotlin source files.
         */
        public val sources: List<Path>

        /**
         * Where to put the output of the compilation.
         */
        public val destination: Path

        /**
         * Get the value for option specified by [key] if it was previously [set] or if it has a default value.
         *
         * @return the previously set value for an option
         * @throws IllegalStateException if the option was not set and has no default value
         */
        public operator fun <V> get(key: Option<V>): V

        /**
         * Set the [value] for option specified by [key], overriding any previous value for that option.
         */
        public operator fun <V> set(key: Option<V>, value: V)

        /**
         * Creates an immutable instance of [LuaKlibCompilationOperation] based on the configuration of this builder.
         */
        public override fun build(): LuaKlibCompilationOperation
    }

    /**
     * Returns a [Builder] initialized with the values of this [LuaKlibCompilationOperation].
     */
    public fun toBuilder(): Builder

    /**
     * An option for configuring a [LuaKlibCompilationOperation].
     */
    public class Option<V> internal constructor(id: String, public val availableSinceVersion: KotlinReleaseVersion) : BaseOption<V>(id)
}
