// This file was generated automatically. See the README.md file
// DO NOT MODIFY IT MANUALLY.

package org.jetbrains.kotlin.buildtools.api.arguments

import java.nio.`file`.Path
import kotlin.String
import kotlin.collections.List
import kotlin.jvm.JvmField
import org.jetbrains.kotlin.buildtools.api.KotlinReleaseVersion

/**
 * @since 2.5.0
 */
public interface LuaCompilerArguments : CommonCompilerArguments {
  /**
   * Get the value for option specified by [key] if it was previously [set] or if it has a default value.
   *
   * @return the previously set value for an option
   * @throws IllegalStateException if the option was not set and has no default value
   */
  public operator fun <V> `get`(key: LuaCompilerArgument<V>): V

  /**
   * An option for configuring [LuaCompilerArguments].
   *
   * @see get
   * @see set    
   */
  public class LuaCompilerArgument<V>(
    public val id: String,
    public val availableSinceVersion: KotlinReleaseVersion,
  )

  /**
   * A builder for [LuaCompilerArguments].
   */
  public interface Builder : CommonCompilerArguments.Builder {
    /**
     * Get the value for option specified by [key] if it was previously [set] or if it has a default value.
     *
     * @return the previously set value for an option
     * @throws IllegalStateException if the option was not set and has no default value
     */
    public operator fun <V> `get`(key: LuaCompilerArgument<V>): V

    /**
     * Set the [value] for option specified by [key], overriding any previous value for that option.
     */
    public operator fun <V> `set`(key: LuaCompilerArgument<V>, `value`: V)

    /**
     * Constructs a new immutable [LuaCompilerArguments] instance with the options set in this builder.
     *
     * @since 2.4.20
     */
    override fun build(): LuaCompilerArguments
  }

  public companion object {
    /**
     * Paths to friend modules.
     *
     * WARNING: this option is EXPERIMENTAL and it may be changed in the future without notice or may be removed entirely.
     */
    @JvmField
    @ExperimentalCompilerArgument
    public val X_FRIEND_MODULES: LuaCompilerArgument<List<Path>?> =
        LuaCompilerArgument("X_FRIEND_MODULES", KotlinReleaseVersion(2, 5, 0))

    /**
     * Paths to common metadata and Kotlin/Lua libraries, separated by the system path separator.
     */
    @JvmField
    public val LIBRARIES: LuaCompilerArgument<List<Path>?> =
        LuaCompilerArgument("LIBRARIES", KotlinReleaseVersion(2, 5, 0))

    /**
     * Select the Lua language dialect (luau, 5.1, or 5.3). Required for compilation.
     */
    @JvmField
    public val LUA_TARGET: LuaCompilerArgument<String?> =
        LuaCompilerArgument("LUA_TARGET", KotlinReleaseVersion(2, 5, 0))
  }
}
