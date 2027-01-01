// This file was generated automatically. See the README.md file
// DO NOT MODIFY IT MANUALLY.

package org.jetbrains.kotlin.buildtools.api.arguments

import kotlin.String
import org.jetbrains.kotlin.buildtools.api.KotlinReleaseVersion

/**
 * @since 2.5.0
 */
public interface LuaCompilerKlibArguments : LuaCompilerArguments {
  /**
   * Get the value for option specified by [key] if it was previously [set] or if it has a default value.
   *
   * @return the previously set value for an option
   * @throws IllegalStateException if the option was not set and has no default value
   */
  public operator fun <V> `get`(key: LuaCompilerKlibArgument<V>): V

  /**
   * An option for configuring [LuaCompilerKlibArguments].
   *
   * @see get
   * @see set    
   */
  public class LuaCompilerKlibArgument<V>(
    public val id: String,
    public val availableSinceVersion: KotlinReleaseVersion,
  )

  /**
   * A builder for [LuaCompilerKlibArguments].
   */
  public interface Builder : LuaCompilerArguments.Builder {
    /**
     * Get the value for option specified by [key] if it was previously [set] or if it has a default value.
     *
     * @return the previously set value for an option
     * @throws IllegalStateException if the option was not set and has no default value
     */
    public operator fun <V> `get`(key: LuaCompilerKlibArgument<V>): V

    /**
     * Set the [value] for option specified by [key], overriding any previous value for that option.
     */
    public operator fun <V> `set`(key: LuaCompilerKlibArgument<V>, `value`: V)

    /**
     * Constructs a new immutable [LuaCompilerKlibArguments] instance with the options set in this builder.
     */
    override fun build(): LuaCompilerKlibArguments
  }

  public companion object
}
