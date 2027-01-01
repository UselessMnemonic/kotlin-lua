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
import org.jetbrains.kotlin.buildtools.api.arguments.LuaCompilerLinkingArguments
import org.jetbrains.kotlin.buildtools.api.internal.BaseOption
import org.jetbrains.kotlin.buildtools.api.lua.LuaPlatformToolchain
import java.nio.file.Path

/**
 * Links a Kotlin/Lua KLIB into an executable script.
 *
 * This interface is not intended to be implemented by the API consumers.
 *
 * Obtain an instance of this interface from [LuaPlatformToolchain.luaLinkingOperationBuilder].
 *
 * @since 2.5.0
 */
@ExperimentalBuildToolsApi
public interface LuaLinkingOperation : BaseCompilationOperation, CancellableBuildOperation<CompilationResult> {

    /**
     * The input klib file.
     */
    public val klib: Path

    /**
     * The output .lua or .luau file.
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
    public val compilerArguments: LuaCompilerLinkingArguments

    /**
     * A builder for configuring and instantiating the [LuaLinkingOperation].
     */
    public interface Builder : BaseCompilationOperation.Builder {
        /**
         * Kotlin compiler configurable options for Lua linking.
         */
        @OptIn(ExperimentalCompilerArgument::class)
        public override val compilerArguments: LuaCompilerLinkingArguments.Builder

        /**
         * The input klib file.
         */
        public val klib: Path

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
         * Creates an immutable instance of [LuaLinkingOperation] based on the configuration of this builder.
         */
        public override fun build(): LuaLinkingOperation
    }

    /**
     * Returns a [Builder] initialized with the values of this [LuaLinkingOperation].
     */
    public fun toBuilder(): Builder

    /**
     * An option for configuring a [LuaLinkingOperation].
     */
    public class Option<V> internal constructor(id: String, public val availableSinceVersion: KotlinReleaseVersion) : BaseOption<V>(id)
}
