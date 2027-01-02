/*
 * Copyright 2010-2025 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.buildtools.api.lua

import org.jetbrains.kotlin.buildtools.api.BaseIncrementalCompilationConfiguration
import org.jetbrains.kotlin.buildtools.api.ExperimentalBuildToolsApi
import org.jetbrains.kotlin.buildtools.api.KotlinReleaseVersion
import org.jetbrains.kotlin.buildtools.api.SourcesChanges
import org.jetbrains.kotlin.buildtools.api.internal.BaseOption
import java.nio.file.Path

/**
 * Represents a configuration that enables incremental compilation.
 *
 * This interface is not intended to be implemented by the API consumers.
 *
 * Currently, the only supported implementation of this interface is [LuaHistoryBasedIncrementalCompilationConfiguration],
 * but more may be added in the future.
 *
 * @see LuaHistoryBasedIncrementalCompilationConfiguration
 * @since 2.5.0
 */
@ExperimentalBuildToolsApi
public interface LuaIncrementalCompilationConfiguration

/**
 * A configuration for incremental compilation based on history files.
 *
 * @property workingDirectory the working directory for the IC operation to store internal objects.
 * @property sourcesChanges changes in the source files, which can be unknown, to-be-calculated, or known.
 * @property modulesInformation information about the modules involved in the incremental compilation.
 *
 * @see org.jetbrains.kotlin.buildtools.api.lua.operations.LuaKlibCompilationOperation.Builder.historyBasedIcConfigurationBuilder
 * @since 2.5.0
 */
@ExperimentalBuildToolsApi
public interface LuaHistoryBasedIncrementalCompilationConfiguration : LuaIncrementalCompilationConfiguration,
    BaseIncrementalCompilationConfiguration {

    public val workingDirectory: Path
    public val sourcesChanges: SourcesChanges
    public val modulesInformation: List<IncrementalModule>

    /**
     * A builder for [LuaHistoryBasedIncrementalCompilationConfiguration].
     *
     * @since 2.5.0
     */
    public interface Builder : BaseIncrementalCompilationConfiguration.Builder {
        /**
         * The working directory for the IC operation to store internal objects
         *
         * @since 2.5.0
         */
        public val workingDirectory: Path

        /**
         * Changes in the source files, which can be unknown, to-be-calculated, or known
         *
         * @since 2.5.0
         */
        public val sourcesChanges: SourcesChanges

        /**
         * Information about the modules involved in the incremental compilation
         */
        public val modulesInformation: List<IncrementalModule>

        /**
         * Get the value for option specified by [key] if it was previously [set] or if it has a default value.
         *
         * @return the previously set value for an option
         * @throws IllegalStateException if the option was not set and has no default value
         * @since 2.5.0
         */
        public operator fun <V> get(key: Option<V>): V

        /**
         * Set the [value] for option specified by [key], overriding any previous value for that option.
         *
         * @since 2.5.0
         */
        public operator fun <V> set(key: Option<V>, value: V)

        /**
         * Creates an immutable instance of [LuaHistoryBasedIncrementalCompilationConfiguration] based on the configuration of this builder.
         *
         * @since 2.5.0
         */
        public fun build(): LuaHistoryBasedIncrementalCompilationConfiguration
    }

    /**
     * Creates a builder for [LuaHistoryBasedIncrementalCompilationConfiguration] that contains a copy of this configuration.
     *
     * @since 2.5.0
     */
    public fun toBuilder(): Builder

    /**
     * An option for configuring a [LuaHistoryBasedIncrementalCompilationConfiguration].
     *
     * @see get
     * @see set
     */
    public class Option<V> internal constructor(
        id: String,
        public val availableSinceVersion: KotlinReleaseVersion,
    ) : BaseOption<V>(id)

    /**
     * Get the value for option specified by [key] if it was previously [set] or if it has a default value.
     *
     * @return the previously set value for an option
     * @throws IllegalStateException if the option was not set and has no default value
     */
    public operator fun <V> get(key: Option<V>): V

    public companion object {
        /**
         * The root project build directory. Only required if it's placed outside of the root project directory.
         *
         * @see BaseIncrementalCompilationConfiguration.ROOT_PROJECT_DIR
         */
        @JvmField
        public val ROOT_PROJECT_BUILD_DIR: Option<Path?> =
            Option("ROOT_PROJECT_BUILD_DIR", availableSinceVersion = KotlinReleaseVersion(2, 5, 0))

        /**
         * The directory where the build history files will be stored.
         *
         * The default value is to use [LuaHistoryBasedIncrementalCompilationConfiguration.workingDirectory] if not specified.
         *
         * The contents of this directory should not be cached, as they are only valid for subsequent local executions.
         */
        @JvmField
        public val HISTORY_FILE_DIR: Option<Path?> = Option("HISTORY_FILE_DIR", availableSinceVersion = KotlinReleaseVersion(2, 5, 0))
    }
}
