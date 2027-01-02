// This file was generated automatically. See the README.md file
// DO NOT MODIFY IT MANUALLY.

@file:OptIn(ExperimentalCompilerArgument::class)

package org.jetbrains.kotlin.buildtools.`internal`.arguments

import java.io.File
import java.lang.IllegalStateException
import kotlin.Any
import kotlin.Boolean
import kotlin.Deprecated
import kotlin.DeprecationLevel
import kotlin.OptIn
import kotlin.String
import kotlin.Suppress
import kotlin.collections.List
import kotlin.collections.MutableMap
import kotlin.collections.MutableSet
import kotlin.collections.Set
import kotlin.collections.emptyList
import kotlin.collections.emptySet
import kotlin.collections.joinToString
import kotlin.collections.map
import kotlin.collections.mutableMapOf
import kotlin.collections.mutableSetOf
import kotlin.collections.toTypedArray
import kotlin.io.path.Path
import kotlin.text.split
import org.jetbrains.kotlin.buildtools.`internal`.DeepCopyable
import org.jetbrains.kotlin.buildtools.`internal`.UseFromImplModuleRestricted
import org.jetbrains.kotlin.buildtools.`internal`.arguments.LuaArgumentsImpl.Companion.LIBRARIES
import org.jetbrains.kotlin.buildtools.`internal`.arguments.LuaArgumentsImpl.Companion.LUA_TARGET
import org.jetbrains.kotlin.buildtools.`internal`.arguments.LuaArgumentsImpl.Companion.OUTPUT
import org.jetbrains.kotlin.buildtools.`internal`.arguments.LuaArgumentsImpl.Companion.X_FRIEND_MODULES
import org.jetbrains.kotlin.buildtools.`internal`.arguments.LuaArgumentsImpl.Companion.X_INCLUDE
import org.jetbrains.kotlin.buildtools.`internal`.arguments.LuaArgumentsImpl.Companion.X_INTEGER_DIVISION_CHECK
import org.jetbrains.kotlin.buildtools.`internal`.arguments.LuaArgumentsImpl.Companion.X_IR_DCE
import org.jetbrains.kotlin.buildtools.`internal`.arguments.LuaArgumentsImpl.Companion.X_KLIB_RELATIVE_PATH_BASE
import org.jetbrains.kotlin.buildtools.`internal`.arguments.LuaArgumentsImpl.Companion.X_LUA_ENABLE_ARRAY_RANGE_CHECKS
import org.jetbrains.kotlin.buildtools.`internal`.arguments.LuaArgumentsImpl.Companion.X_LUA_INTEGER_WIDTH
import org.jetbrains.kotlin.buildtools.`internal`.arguments.LuaArgumentsImpl.Companion.X_LUA_LONG_AS_NUMBER
import org.jetbrains.kotlin.buildtools.`internal`.arguments.LuaArgumentsImpl.Companion.X_LUA_STRONG_NUMBER_CHECK
import org.jetbrains.kotlin.buildtools.api.DelicateBuildToolsApi
import org.jetbrains.kotlin.buildtools.api.KotlinReleaseVersion
import org.jetbrains.kotlin.buildtools.api.arguments.ExperimentalCompilerArgument
import org.jetbrains.kotlin.buildtools.api.arguments.LuaCompilerArguments
import org.jetbrains.kotlin.buildtools.api.arguments.LuaCompilerKlibArguments
import org.jetbrains.kotlin.buildtools.api.arguments.LuaCompilerLinkingArguments
import org.jetbrains.kotlin.cli.common.arguments.CommonToolArguments
import org.jetbrains.kotlin.cli.common.arguments.K2LuaCompilerArguments
import org.jetbrains.kotlin.cli.common.arguments.parseCommandLineArguments
import org.jetbrains.kotlin.cli.common.arguments.validateArgumentsAllErrors
import org.jetbrains.kotlin.compilerRunner.toArgumentStrings as compilerToArgumentStrings
import org.jetbrains.kotlin.config.KotlinCompilerVersion.VERSION as KC_VERSION

internal class LuaArgumentsImpl(
  argumentValidationErrors: Set<String> = emptySet(),
  restrictedArgViolations: List<RestrictedArgViolation> = emptyList(),
  argumentParseDiagnostics: ArgumentParseDiagnostics = ArgumentParseDiagnostics(),
) : CommonCompilerArgumentsImpl(argumentValidationErrors, restrictedArgViolations, argumentParseDiagnostics),
    LuaCompilerArguments,
    LuaCompilerArguments.Builder,
    LuaCompilerKlibArguments,
    LuaCompilerKlibArguments.Builder,
    LuaCompilerLinkingArguments,
    LuaCompilerLinkingArguments.Builder,
    DeepCopyable<LuaArgumentsImpl> {
  private val optionsMap: MutableMap<String, Any?> = mutableMapOf()
  init {
    applyCompilerArguments(K2LuaCompilerArguments())
  }

  @Suppress("UNCHECKED_CAST")
  public operator fun <V> `get`(key: LuaArgument<V>): V = optionsMap[key.id] as V

  public operator fun <V> `set`(key: LuaArgument<V>, `value`: V) {
    optionsMap[key.id] = `value`
  }

  public operator fun contains(key: LuaArgument<*>): Boolean = key.id in optionsMap

  private operator fun `get`(key: String): Any? = LuaArgumentValueAdapter.toApi(optionsMap[key])

  private operator fun `set`(key: String, `value`: Any?) {
    optionsMap[key] = LuaArgumentValueAdapter.toImpl(`value`)
  }

  @Suppress("UNCHECKED_CAST")
  @UseFromImplModuleRestricted
  override operator fun <V> `get`(key: LuaCompilerArguments.LuaCompilerArgument<V>): V {
    check(key.id in optionsMap) { "Argument ${key.id} is not set and has no default value" }
    return this[key.id] as V
  }

  @UseFromImplModuleRestricted
  override operator fun <V> `set`(key: LuaCompilerArguments.LuaCompilerArgument<V>, `value`: V) {
    if (key.availableSinceVersion > KotlinReleaseVersion(2, 5, 0)) {
      throw IllegalStateException("${key.id} is available only since ${key.availableSinceVersion}")
    }
    this[key.id] = `value`
  }

  @Suppress("UNCHECKED_CAST")
  @UseFromImplModuleRestricted
  override operator fun <V> `get`(key: LuaCompilerKlibArguments.LuaCompilerKlibArgument<V>): V {
    check(key.id in optionsMap) { "Argument ${key.id} is not set and has no default value" }
    return this[key.id] as V
  }

  @UseFromImplModuleRestricted
  override operator fun <V> `set`(key: LuaCompilerKlibArguments.LuaCompilerKlibArgument<V>, `value`: V) {
    if (key.availableSinceVersion > KotlinReleaseVersion(2, 5, 0)) {
      throw IllegalStateException("${key.id} is available only since ${key.availableSinceVersion}")
    }
    this[key.id] = `value`
  }

  @Suppress("UNCHECKED_CAST")
  @UseFromImplModuleRestricted
  override operator fun <V> `get`(key: LuaCompilerLinkingArguments.LuaCompilerLinkingArgument<V>): V {
    check(key.id in optionsMap) { "Argument ${key.id} is not set and has no default value" }
    return this[key.id] as V
  }

  @UseFromImplModuleRestricted
  override operator fun <V> `set`(key: LuaCompilerLinkingArguments.LuaCompilerLinkingArgument<V>, `value`: V) {
    if (key.availableSinceVersion > KotlinReleaseVersion(2, 5, 0)) {
      throw IllegalStateException("${key.id} is available only since ${key.availableSinceVersion}")
    }
    this[key.id] = `value`
  }

  override fun deepCopy(): LuaArgumentsImpl = LuaArgumentsImpl(argumentValidationErrors.toSet(), restrictedArgViolations.toList(), argumentParseDiagnostics.copy()).also { newArgs -> newArgs.applyCompilerArguments(toCompilerArguments()) }

  override fun build(): LuaArgumentsImpl = deepCopy()

  @Suppress("DEPRECATION")
  public fun toCompilerArguments(): K2LuaCompilerArguments {
    val arguments = K2LuaCompilerArguments()
    super.toCompilerArguments(arguments)
    val unknownArgs = optionsMap.keys.filter { it !in knownArguments }
    if (unknownArgs.isNotEmpty()) {
      throw IllegalStateException("Unknown arguments: ${unknownArgs.joinToString()}")
    }
    if (X_FRIEND_MODULES in this) { arguments.friendModules = get(X_FRIEND_MODULES)?.map { it.absolutePathStringOrThrow() }?.also { list -> list.checkNoneContains("${File.pathSeparator}") }?.joinToString(File.pathSeparator)}
    if (X_INCLUDE in this) { arguments.includes = get(X_INCLUDE)?.absolutePathStringOrThrow()}
    if (X_INTEGER_DIVISION_CHECK in this) { arguments.integerDivisionCheck = get(X_INTEGER_DIVISION_CHECK)}
    if (X_IR_DCE in this) { arguments.irDce = get(X_IR_DCE)}
    if (X_KLIB_RELATIVE_PATH_BASE in this) { arguments.relativePathBases = get(X_KLIB_RELATIVE_PATH_BASE).map { it.absolutePathStringOrThrow() }.also { list -> list.checkNoneContains(",") }.toTypedArray()}
    if (X_LUA_ENABLE_ARRAY_RANGE_CHECKS in this) { arguments.luaEnableArrayRangeChecks = get(X_LUA_ENABLE_ARRAY_RANGE_CHECKS)}
    if (X_LUA_INTEGER_WIDTH in this) { arguments.luaIntegerWidth = get(X_LUA_INTEGER_WIDTH)}
    if (X_LUA_LONG_AS_NUMBER in this) { arguments.luaLongAsNumber = get(X_LUA_LONG_AS_NUMBER)}
    if (X_LUA_STRONG_NUMBER_CHECK in this) { arguments.luaStrongNumberCheck = get(X_LUA_STRONG_NUMBER_CHECK)}
    if (LIBRARIES in this) { arguments.libraries = get(LIBRARIES)?.map { it.absolutePathStringOrThrow() }?.also { list -> list.checkNoneContains("${File.pathSeparator}") }?.joinToString(File.pathSeparator)}
    if (LUA_TARGET in this) { arguments.luaTarget = get(LUA_TARGET)}
    if (OUTPUT in this) { arguments.outputFile = get(OUTPUT)}
    arguments.internalArguments = parseCommandLineArguments<K2LuaCompilerArguments>(internalArguments.toList()).internalArguments
    populateExplicitArguments(arguments)
    return arguments
  }

  @Suppress("DEPRECATION")
  protected fun applyCompilerArguments(arguments: K2LuaCompilerArguments) {
    super.applyCompilerArguments(arguments)
    try { this[X_FRIEND_MODULES] = arguments.friendModules?.split(File.pathSeparator)?.map { Path(it) } } catch (_: NoSuchMethodError) {  }
    try { this[X_INCLUDE] = arguments.includes?.let { Path(it) } } catch (_: NoSuchMethodError) {  }
    try { this[X_INTEGER_DIVISION_CHECK] = arguments.integerDivisionCheck } catch (_: NoSuchMethodError) {  }
    try { this[X_IR_DCE] = arguments.irDce } catch (_: NoSuchMethodError) {  }
    try { this[X_KLIB_RELATIVE_PATH_BASE] = arguments.relativePathBases.mapOrEmpty { Path(it) } } catch (_: NoSuchMethodError) {  }
    try { this[X_LUA_ENABLE_ARRAY_RANGE_CHECKS] = arguments.luaEnableArrayRangeChecks } catch (_: NoSuchMethodError) {  }
    try { this[X_LUA_INTEGER_WIDTH] = arguments.luaIntegerWidth } catch (_: NoSuchMethodError) {  }
    try { this[X_LUA_LONG_AS_NUMBER] = arguments.luaLongAsNumber } catch (_: NoSuchMethodError) {  }
    try { this[X_LUA_STRONG_NUMBER_CHECK] = arguments.luaStrongNumberCheck } catch (_: NoSuchMethodError) {  }
    try { this[LIBRARIES] = arguments.libraries?.split(File.pathSeparator)?.map { Path(it) } } catch (_: NoSuchMethodError) {  }
    try { this[LUA_TARGET] = arguments.luaTarget } catch (_: NoSuchMethodError) {  }
    try { this[OUTPUT] = arguments.outputFile } catch (_: NoSuchMethodError) {  }
    internalArguments.addAll(arguments.internalArguments.map { it.stringRepresentation })
  }

  @Suppress("DEPRECATION")
  public fun toCompilerArgumentsAffectingOutcome(arguments: K2LuaCompilerArguments = K2LuaCompilerArguments()): K2LuaCompilerArguments {
    super.toCompilerArgumentsAffectingOutcome(arguments)
    if (X_FRIEND_MODULES in this) { arguments.friendModules = get(X_FRIEND_MODULES)?.map { it.absolutePathStringOrThrow() }?.also { list -> list.checkNoneContains("${File.pathSeparator}") }?.joinToString(File.pathSeparator)}
    if (X_INCLUDE in this) { arguments.includes = get(X_INCLUDE)?.absolutePathStringOrThrow()}
    if (X_INTEGER_DIVISION_CHECK in this) { arguments.integerDivisionCheck = get(X_INTEGER_DIVISION_CHECK)}
    if (X_IR_DCE in this) { arguments.irDce = get(X_IR_DCE)}
    if (X_KLIB_RELATIVE_PATH_BASE in this) { arguments.relativePathBases = get(X_KLIB_RELATIVE_PATH_BASE).map { it.absolutePathStringOrThrow() }.also { list -> list.checkNoneContains(",") }.toTypedArray()}
    if (X_LUA_ENABLE_ARRAY_RANGE_CHECKS in this) { arguments.luaEnableArrayRangeChecks = get(X_LUA_ENABLE_ARRAY_RANGE_CHECKS)}
    if (X_LUA_INTEGER_WIDTH in this) { arguments.luaIntegerWidth = get(X_LUA_INTEGER_WIDTH)}
    if (X_LUA_LONG_AS_NUMBER in this) { arguments.luaLongAsNumber = get(X_LUA_LONG_AS_NUMBER)}
    if (X_LUA_STRONG_NUMBER_CHECK in this) { arguments.luaStrongNumberCheck = get(X_LUA_STRONG_NUMBER_CHECK)}
    if (LIBRARIES in this) { arguments.libraries = get(LIBRARIES)?.map { it.absolutePathStringOrThrow() }?.also { list -> list.checkNoneContains("${File.pathSeparator}") }?.joinToString(File.pathSeparator)}
    if (LUA_TARGET in this) { arguments.luaTarget = get(LUA_TARGET)}
    if (OUTPUT in this) { arguments.outputFile = get(OUTPUT)}
    return arguments
  }

  @Deprecated(
    message = "This method is deprecated. Use applyCommandLineArguments instead.",
    level = DeprecationLevel.WARNING,
  )
  override fun applyArgumentStrings(arguments: List<String>) {
    val compilerArgs: K2LuaCompilerArguments = parseCommandLineArguments(arguments)
    collectRestrictedArgViolations(compilerArgs, K2LuaCompilerArguments())
    validateArgumentsAllErrors(compilerArgs.errors).forEach { _argumentValidationErrors.add(it) }
    argumentParseDiagnostics.record(compilerArgs, arguments) { toCompilerArguments() }
    applyCompilerArguments(compilerArgs)
  }

  @DelicateBuildToolsApi
  override fun applyCommandLineArguments(arguments: List<String>) {
    val compilerArgs = toCompilerArguments()
    parseCommandLineArguments(arguments, compilerArgs, false)
    handleCustomPluginArguments(this, compilerArgs)
    collectRestrictedArgViolations(compilerArgs, K2LuaCompilerArguments())
    validateArgumentsAllErrors(compilerArgs.errors).forEach { _argumentValidationErrors.add(it) }
    argumentParseDiagnostics.record(compilerArgs, arguments) { toCompilerArguments() }
    applyCompilerArguments(compilerArgs)
  }

  override fun toArgumentStrings(): List<String> {
    val arguments = toCompilerArguments().compilerToArgumentStrings(allowArgFileInValues = false)
    return arguments
  }

  @Suppress("DEPRECATION")
  internal override fun collectRestrictedArgViolations(compilerArgs: CommonToolArguments, defaultArgs: CommonToolArguments) {
    super.collectRestrictedArgViolations(compilerArgs, defaultArgs)
    val args = compilerArgs as K2LuaCompilerArguments
    val castedDefaults = defaultArgs as K2LuaCompilerArguments
    if (args.outputFile != castedDefaults.outputFile) _restrictedArgViolations.add(RestrictedArgViolation.Error("Argument '-output' is not supported in the Build Tools API. The destination is configured by the Lua build operation."))
    if (args.includes != castedDefaults.includes) _restrictedArgViolations.add(RestrictedArgViolation.Error("Argument '-Xinclude' is not supported in the Build Tools API. The entry KLIB is configured by the Lua linking operation."))
  }

  /**
   * Returns a sorted list of compiler argument strings representing only the arguments
   * that affect the compilation outcome (i.e. those with [affectsCompilationOutcome][org.jetbrains.kotlin.arguments.dsl.base.KotlinCompilerArgument.affectsCompilationOutcome] set to true).
   * Arguments with default values are omitted from the output, because [toCompilerArgumentsAffectingOutcome]
   * only sets arguments that have been explicitly assigned, and [compilerToArgumentStrings][org.jetbrains.kotlin.compilerRunner.toArgumentStrings]
   * skips properties whose value matches the default.
   */
  public fun toCompilationInputs(): List<String> = toCompilerArgumentsAffectingOutcome().compilerToArgumentStrings(allowArgFileInValues = false).sorted()

  public class LuaArgument<V>(
    public val id: String,
  ) {
    init {
      knownArguments.add(id)}
  }

  public companion object {
    private val knownArguments: MutableSet<String> = mutableSetOf()

    public val X_FRIEND_MODULES: LuaArgument<List<java.nio.`file`.Path>?> =
        LuaArgument("X_FRIEND_MODULES")

    public val X_INCLUDE: LuaArgument<java.nio.`file`.Path?> = LuaArgument("X_INCLUDE")

    public val X_INTEGER_DIVISION_CHECK: LuaArgument<Boolean> =
        LuaArgument("X_INTEGER_DIVISION_CHECK")

    public val X_IR_DCE: LuaArgument<Boolean> = LuaArgument("X_IR_DCE")

    public val X_KLIB_RELATIVE_PATH_BASE: LuaArgument<List<java.nio.`file`.Path>> =
        LuaArgument("X_KLIB_RELATIVE_PATH_BASE")

    public val X_LUA_ENABLE_ARRAY_RANGE_CHECKS: LuaArgument<Boolean> =
        LuaArgument("X_LUA_ENABLE_ARRAY_RANGE_CHECKS")

    public val X_LUA_INTEGER_WIDTH: LuaArgument<String?> = LuaArgument("X_LUA_INTEGER_WIDTH")

    public val X_LUA_LONG_AS_NUMBER: LuaArgument<Boolean> = LuaArgument("X_LUA_LONG_AS_NUMBER")

    public val X_LUA_STRONG_NUMBER_CHECK: LuaArgument<Boolean> =
        LuaArgument("X_LUA_STRONG_NUMBER_CHECK")

    public val LIBRARIES: LuaArgument<List<java.nio.`file`.Path>?> = LuaArgument("LIBRARIES")

    public val LUA_TARGET: LuaArgument<String?> = LuaArgument("LUA_TARGET")

    public val OUTPUT: LuaArgument<String?> = LuaArgument("OUTPUT")
  }
}
