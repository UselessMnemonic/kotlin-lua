// This file was generated automatically. See the README.md file
// DO NOT MODIFY IT MANUALLY.

package org.jetbrains.kotlin.buildtools.api.arguments

import kotlin.Boolean
import kotlin.String
import kotlin.jvm.JvmField
import org.jetbrains.kotlin.buildtools.api.KotlinReleaseVersion

/**
 * @since 2.5.0
 */
public interface LuaCompilerLinkingArguments : LuaCompilerArguments {
  /**
   * Get the value for option specified by [key] if it was previously [set] or if it has a default value.
   *
   * @return the previously set value for an option
   * @throws IllegalStateException if the option was not set and has no default value
   */
  public operator fun <V> `get`(key: LuaCompilerLinkingArgument<V>): V

  /**
   * An option for configuring [LuaCompilerLinkingArguments].
   *
   * @see get
   * @see set    
   */
  public class LuaCompilerLinkingArgument<V>(
    public val id: String,
    public val availableSinceVersion: KotlinReleaseVersion,
  )

  /**
   * A builder for [LuaCompilerLinkingArguments].
   */
  public interface Builder : LuaCompilerArguments.Builder {
    /**
     * Get the value for option specified by [key] if it was previously [set] or if it has a default value.
     *
     * @return the previously set value for an option
     * @throws IllegalStateException if the option was not set and has no default value
     */
    public operator fun <V> `get`(key: LuaCompilerLinkingArgument<V>): V

    /**
     * Set the [value] for option specified by [key], overriding any previous value for that option.
     */
    public operator fun <V> `set`(key: LuaCompilerLinkingArgument<V>, `value`: V)

    /**
     * Constructs a new immutable [LuaCompilerLinkingArguments] instance with the options set in this builder.
     */
    override fun build(): LuaCompilerLinkingArguments
  }

  public companion object {
    /**
     * Check for division by zero in integer arithmetic and throw ArithmeticException.
     *
     * WARNING: this option is EXPERIMENTAL and it may be changed in the future without notice or may be removed entirely.
     */
    @JvmField
    @ExperimentalCompilerArgument
    public val X_INTEGER_DIVISION_CHECK: LuaCompilerLinkingArgument<Boolean> =
        LuaCompilerLinkingArgument("X_INTEGER_DIVISION_CHECK", KotlinReleaseVersion(2, 5, 0))

    /**
     * Perform experimental dead code elimination.
     *
     * WARNING: this option is EXPERIMENTAL and it may be changed in the future without notice or may be removed entirely.
     */
    @JvmField
    @ExperimentalCompilerArgument
    public val X_IR_DCE: LuaCompilerLinkingArgument<Boolean> =
        LuaCompilerLinkingArgument("X_IR_DCE", KotlinReleaseVersion(2, 5, 0))

    /**
     * Check Kotlin array indices and throw IndexOutOfBoundsException on out-of-range access.
     *
     * WARNING: this option is EXPERIMENTAL and it may be changed in the future without notice or may be removed entirely.
     */
    @JvmField
    @ExperimentalCompilerArgument
    public val X_LUA_ENABLE_ARRAY_RANGE_CHECKS: LuaCompilerLinkingArgument<Boolean> =
        LuaCompilerLinkingArgument("X_LUA_ENABLE_ARRAY_RANGE_CHECKS", KotlinReleaseVersion(2, 5, 0))

    /**
     * Set the minimum Lua 5.3 integer width in bits (default: 32).
     *
     * WARNING: this option is EXPERIMENTAL and it may be changed in the future without notice or may be removed entirely.
     */
    @JvmField
    @ExperimentalCompilerArgument
    public val X_LUA_INTEGER_WIDTH: LuaCompilerLinkingArgument<String?> =
        LuaCompilerLinkingArgument("X_LUA_INTEGER_WIDTH", KotlinReleaseVersion(2, 5, 0))

    /**
     * Erase Long to a native Lua number. Requires Lua 5.3 with -Xlua-integer-width=64.
     *
     * WARNING: this option is EXPERIMENTAL and it may be changed in the future without notice or may be removed entirely.
     */
    @JvmField
    @ExperimentalCompilerArgument
    public val X_LUA_LONG_AS_NUMBER: LuaCompilerLinkingArgument<Boolean> =
        LuaCompilerLinkingArgument("X_LUA_LONG_AS_NUMBER", KotlinReleaseVersion(2, 5, 0))

    /**
     * Distinguish integer and floating-point values in Lua 5.3 type checks and casts.
     *
     * WARNING: this option is EXPERIMENTAL and it may be changed in the future without notice or may be removed entirely.
     */
    @JvmField
    @ExperimentalCompilerArgument
    public val X_LUA_STRONG_NUMBER_CHECK: LuaCompilerLinkingArgument<Boolean> =
        LuaCompilerLinkingArgument("X_LUA_STRONG_NUMBER_CHECK", KotlinReleaseVersion(2, 5, 0))
  }
}
