# Kotlin/Lua compiler architecture

## Decisions in Milestone 1A

`:core:language.targets` defines both `LuaPlatform` and its registry,
`LuaPlatforms`. The registry wraps `DefaultSimpleLuaPlatform` in
`defaultLuaPlatform`. The metadata CLI maps `Lua` to the same singleton.
This default identifies the family without selecting a dialect.
A mixed Lua and JS source set is common and cannot use the web-only pipeline.

`:lua:lua.config` defines `LuaTarget` and the compiler configuration key.
Like `JvmTarget`, each choice has an explicit spelling.
Like JS `EcmaVersion`, the choice lives in compiler configuration independently
of platform identity. The spellings `luau`, `5.1` and `5.3` identify Luau and the corresponding
PUC Lua output versions. Never compare enum
ordinals to infer capabilities.

`CompilerConfiguration.luaTarget` is unset until selected. There is no
default dialect. Additional
Lua versions need their own implementation and validation. The legacy
`CommonPlatforms.defaultCommonPlatform` stays unchanged for compatibility.
The simple platform registry includes Lua. Statistics identify it explicitly.
Analysis API and JPS reject Lua until the corresponding services exist.

Regenerate the configuration key with
`./gradlew :lua:lua.config:generateConfigurationKeys`. Its source is
`LuaConfigurationKeysContainer` in `:compiler:config:configuration-keys-generator`.
Run `./gradlew :compiler:tests-integration:test --tests '*LuaPlatformTest'` for the
identity and selection tests.

## Kotlin Multiplatform foundation (1A)

The standalone CLI and Kotlin Gradle Plugin (KGP) must drive one compiler
pipeline. KGP owns task inputs, dependencies and outputs. The compiler owns
language semantics, diagnostics, lowering and emission.

Implemented in this fork:

- `KotlinPlatformType.lua` identifies the family in Gradle. The default
  hierarchy includes a Lua group under common for main and test compilations.
  The experimental `lua()` and `luau()` DSLs register the targets. KGP selects the stdlib through Gradle module metadata.
  The external target API rejects Lua compilation.
- `KotlinMetadataCompilationTargetPlatformConfiguration` maps Lua compilations
  to `Lua` for `KotlinCompileCommon`. The metadata CLI and generated Build
  Tools API accept this family name. Multiple dialects project to one
  metadata platform. `FirLuaSessionFactory.ForMetadata` supplies Kotlin's
  shared imports through the FIR metadata session factory. It is the only
  Lua specialization of `AbstractFirKlibSessionFactory`. This supports
  analyzing an `expect` declaration and writing common
  metadata. It does not check an `actual` implementation or emit Lua IR.
  A Lua artifact cannot substitute for common metadata.
- The internal Gradle matching schema uses `org.jetbrains.kotlin.lua.dialect`
  alongside the platform attribute. Consumers request `lua` or `luau` independently
  of the output version. An exact match takes precedence over an explicit
  `portable` producer. A dialect-specific producer must match the consumer.
  These rules select **declared** variants. They do not prove KLIB safety.

Run the focused regression tests with
`./gradlew :compiler:tests-integration:test --tests '*CliTestGenerated*Metadata*'`
and `./gradlew :kotlin-gradle-plugin:test --tests '*LuaAttributesTest'`.

KGP publishes an explicit dialect attribute on each Lua API and sources
variant. Gradle can also match third-party variants missing an attribute.
Absence of an attribute is no guarantee of portability. The compiler checks
the ABI version, platform and required native types of each KLIB on the
resolved classpath, including transitive dependencies.

## Compiler invocation (1B.1–1B.4b)

Build with `./gradlew dist`. Run `dist/kotlinc/bin/kotlinc-lua` (or
`kotlinc-lua.bat` on Windows) with `-help` or `-version` without a dialect.
Choose `-lua-target luau`, `-lua-target 5.1` or `-lua-target 5.3` explicitly.
By default the CLI loads `kotlin-stdlib-common.klib` and one platform library
from the Kotlin home’s `lib` directory. PUC 5.1 and 5.3 share `kotlin-stdlib-lua.klib`.
Luau uses `kotlin-stdlib-luau.klib`. An explicit `-libraries` replaces this
list, including when bootstrapping a standard library. Separate paths with
the system path separator. The frontend currently requires the default
light tree parser. Save this example as `Seating.kt` in a scratch directory.

```kotlin
fun seatsLeft(capacity: Int, reserved: Int): Int = capacity - reserved
fun main() { println(seatsLeft(12, 5)) }
```

From the repository root on Linux or macOS, substitute the source path
in the following command.

```bash
./gradlew dist
dist/kotlinc/bin/kotlinc-lua -lua-target 5.1 -output /tmp/seating.lua /path/to/Seating.kt
lua5.1 /tmp/seating.lua
dist/kotlinc/bin/kotlinc-lua -lua-target luau -output /tmp/seating.luau /path/to/Seating.kt
luau /tmp/seating.luau
```

Each script prints `7`. For a script, supply an explicit `-output` ending in `.lua` or
`.luau`. Only `-lua-target` selects the dialect. Frontend errors and
unsupported constructs leave any existing output untouched. The launcher
rejects `-Xdump-perf` before the common pipeline can write a report.

Use `-verbose -Xreport-perf` to see the shared compiler phase measurements.
KLIB builds report IR serialization and KLIB writing. Add `-Xdetailed-perf`
for archive sizes by component. Script builds report IR linking and lowering
separately.

`:compiler:cli-lua` provides `K2LuaCompiler`. Its `LuaCliPipeline` runs
eight phases for script compilation.

1. `LuaConfigurationPipelinePhase` sets the platform, translates the dialect
   through `LuaTarget.fromString` and registers libraries and source roots.
2. `LuaFrontendPipelinePhase` collects files, loads dependency metadata and runs
   FIR resolution and checkers.
3. `FrontendFilesForPluginsGenerationPipelinePhase` groups plugin-generated
   top-level declarations into synthetic FIR files and reports their paths to
   the incremental compiler. This also runs before KLIB serialization.
4. `LuaFir2IrPipelinePhase` converts checked FIR to in-memory IR and
   binds common calls to their actual declarations.
5. `LuaIrLinkingPipelinePhase` resolves reachable KLIB declarations and
   creates the backend context. The compiler reports IR linking separately
   from lowering. KLIB-only builds branch to serialization after step 4.
6. `LuaIrLoweringPipelinePhase` runs lowerings on the linked dependencies
   and main module, then validates IR when verification is enabled.
7. `LuaCodegenPipelinePhase` translates the linked modules into a
   `LuaBackendPipelineArtifact` containing a `LuaProgram`.
8. `LuaWriteOutputsPipelinePhase` renders the whole program as one script.
   Scripts and packed KLIBs both use a temporary file in the output directory
   before replacing the destination.

### Lua 5.3 numeric options

Select the minimum guaranteed signed integer width at final compilation.
The compiler does not probe the machine running Gradle or the CLI.
Lua 5.3 defaults to `-Xlua-integer-width=32`. Both widths require binary64
floats. A stock `LUA_32BITS` configuration uses single-precision floats.

| Lua 5.3 options | Typed Long and ULong | Long through Any, generics or dynamic |
| --- | --- | --- |
| Default or width 32 | Two signed words | KLong |
| Width 64 | Native integer | KLong |
| Width 64 and `-Xlua-long-as-number` | Native integer | Native number |

Nullable storage adds nil. ULong retains its own nominal box at erased
boundaries in all modes. At width 64, the backend uses integer arithmetic
to split and recombine signed words when crossing the KLong boundary.
Addition, subtraction, negation and multiplication use native integers.
Other operations can reuse the shared two-word algorithms.

Floating-point `toBits()` canonicalizes NaN. For `toRawBits()` and
`fromBits()`, Lua 5.3 and Luau reinterpret bytes using `string.pack` and
`string.unpack`. Stock Lua 5.1 uses arithmetic conversion, preserving
finite values, signed zero and infinities. It cannot recover NaN payloads
and returns canonical NaN bits instead.

`-Xlua-strong-number-check` independently opts in to `math.type` checks.
Byte, Short and Int accept integer values without a range check. Float
and Double accept floats. With native Long erasure, Long follows Int.
Ordinary checks accept either numeric subtype. A successful numeric cast
preserves the payload, including fractions. Use explicit conversions for
truncation. Lua 5.1 and Luau keep two-word Long storage and ordinary checks.

Pass the same flags through Gradle's `compilerOptions.freeCompilerArgs`.
The final link selects all three options. KLIBs remain portable. Script
headers record these settings. Split artifacts verify width and Long
erasure against the shared chunk before loading subsequent definitions.

### Separate compilation

An `-output` ending in `.klib` selects `LuaKlibSerializationPipelinePhase`
after FIR-to-IR. A library needs no entry point. Its filename stem is the
module name. The shared serializer writes FIR metadata and IR before script
lowerings remove type aliases. The manifest records `builtins_platform=LUA`.
The producer still selects a dialect for analysis.

For example, put a top-level function in `Seats.kt` and call it from
`main` in `Main.kt`. On Unix, run

```sh
stdlib=dist/kotlinc/lib/kotlin-stdlib-common.klib:dist/kotlinc/lib/kotlin-stdlib-lua.klib
dist/kotlinc/bin/kotlinc-lua -lua-target 5.1 -output /tmp/seats.klib Seats.kt
dist/kotlinc/bin/kotlinc-lua -lua-target 5.1 -libraries "$stdlib:/tmp/seats.klib" -output /tmp/main.lua Main.kt
lua5.1 /tmp/main.lua
```

The consumer resolves declarations from metadata. `LuaIrLinker` matches
external functions, classes and their members by IR signature and uses
`KotlinIrLinker` to load reachable bodies, including private callees.
Common metadata has no IR.
The linker reuses FIR symbols for those declarations. Only the consuming
module supplies the script entry point. Supply all dependencies explicitly.
This supports the existing script subset and same-version compiler builds.

### Generated options

The argument description in `compiler/arguments` feeds the JSON schema,
`K2LuaCompilerArguments` and Gradle option generation. The public
`org.jetbrains.kotlin.gradle.dsl.LuaTarget` enum in
`:kotlin-gradle-compiler-types` is generated from the compiler enum.
`KotlinLuaCompilerOptions.luaTarget` is a Gradle `Property<LuaTarget>`
without a convention. The generated helper copies the selected spelling
into the same argument class that the CLI parser fills. An unset property
remains absent so the compiler can diagnose it. There is no target DSL yet.

Regenerate argument classes and copies with
`./gradlew :compiler:arguments:generateJson :compiler:cli-base:generateCliArguments :generators:generateCompilerArgumentsCopy`.
Run `./gradlew :generators:generateGradleCompilerTypes` before
`./gradlew :generators:generateGradleOptions` when the dialect enum changes,
then refresh the plugin API with `./gradlew :kotlin-gradle-plugin-api:apiDump`.

### KMP compilation inputs (1B.2d)

`Kotlin2LuaCompile.createCompilerArguments` uses the same argument categories
as `Kotlin2JsCompile`. The compile task reads explicit API and return-value
checker modes from KGP for each compilation. It uses the generated options
helper for dialect selection and KGP's `K2MultiplatformStructure` for
fragment names, refinement edges and source membership. Tooling can request
primitive options without resolving files. The dependency contribution
passes metadata and Lua KLIB paths via `-libraries`. The source contribution
adds source paths and their fragment assignments.

`KotlinLuaCompilerArgumentsProducerTest` round-trips named main and test
inputs through the CLI parser. `LuaCompilerInvocationTest` exercises
the corresponding fragment flags through FIR for both dialects, including
an incompatible actual return type.

### Linking an application KLIB

Use `-Xinclude` to select the main module, following Kotlin/JS. Pass its
dependencies through `-libraries`. For example, with common metadata and
the PUC stdlib in `$libraries`:

```sh
kotlinc-lua -lua-target 5.1 -libraries "$libraries" -output app.klib App.kt
kotlinc-lua -lua-target 5.1 -libraries "$libraries" -Xinclude=app.klib -output legacy.lua
kotlinc-lua -lua-target 5.3 -libraries "$libraries" -Xinclude=app.klib -output modern.lua
```

The link invocation rejects source files and requires a script output.
An empty frontend session supplies built-ins and external symbol lookup.
The IR linker loads the entire entry module, including unreferenced exports,
and deserializes dependencies on demand. The normal lowering and code
generation phases operate on that entry module. No source files are needed
at link time. Backend options apply independently to each output.

### Kotlin Multiplatform executables

Use the Kotlin Multiplatform plugin and standard libraries from the same
fork build. With the plugin applied, declare the executable names in
`build.gradle.kts`. Each binary inherits target compiler options.

```kotlin
import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dsl.LuaTarget

@OptIn(ExperimentalKotlinGradlePluginApi::class)
kotlin {
    lua {
        binaries {
            executable("legacy")
            executable("modern") {
                compilerOptions { luaTarget.set(LuaTarget.LUA_5_3) }
            }
        }
    }
    luau {
        binaries { executable("game") }
    }
}
```

Run `./gradlew assemble` for all declared executables or select one
link task such as `linkModernLua`. The `new-mpp-lua` integration test
project demonstrates shared code, platform actuals and binary-specific
compiler arguments. Apply `maven-publish` to publish a library.

`KotlinMultiplatformTargetPresetAction` registers a `KotlinLuaTargetPreset`
for each of the two target kinds, `lua` and `luau`. As in Kotlin/Wasm, the
DSL looks up the registered preset and calls KMP’s `configureOrCreate`.
Each target kind has its own dependency graph. A second target of the same kind triggers the standard duplicate
target diagnostic, even with a different name. As with Kotlin/JVM bytecode
versions, PUC Lua versions are compiler options. They create no presets,
source sets or dependency variants.

**External KMP targets.** An external target using `KotlinPlatformType.lua`
must select a dialect on its target-level `KotlinLuaCompilerOptions` before
dependency resolution. The dialect supplies the variant attribute. Lua 5.1
and Lua 5.3 select the same PUC variant. Built-in and external compilations
use `KotlinLuaCompilerOptionsFactory`, inherit target options through KMP's
compilation configurator and register `Kotlin2LuaCompile` through the same
source set processor. External target authors own binary registration and
publication of their artifacts.

The canonical target names produce this hierarchy.

| Shared sources | PUC Lua leaf | Luau leaf |
| --- | --- | --- |
| `commonMain` → `luaCommonMain` | `luaMain` | `luauMain` |
| `commonTest` → `luaCommonTest` | `luaTest` | `luauTest` |

KMP generates source-set accessors for these names. For example, with both
default targets declared, use `sourceSets.luaCommonMain.dependencies { … }`
for shared libraries and `sourceSets.luauMain.dependencies { … }` for Luau.
Custom target names change the leaf names only. In custom hierarchy templates,
`withLua()` selects PUC Lua and `withLuau()` selects Luau, including renamed
targets. Selecting a Lua version on a binary leaves this grouping unchanged.
Test compilations associate with main. The existing internal script task uses the target's default
compiler setting (`5.1` or `luau`). The CLI also accepts `5.3` for PUC Lua.

**Named binaries (KL-051).** Each compilation produces a KLIB. Register an
executable on `KotlinLuaTargetDsl.binaries` to emit a script. Each
`KotlinLuaLink` task consumes the main KLIB via `-Xinclude`
and shares the compilation's libraries. It writes to
`build/bin/<target>/<name>/<name>.lua` with its own backend options.
A PUC target can link both 5.1 and 5.3 binaries. Luau requires its own
compilation.

`KotlinLuaCompilationFactory` delegates to `KotlinCompilationImplFactory`.
Its standard K2 configurator supplies fragments and refinement edges to
`Kotlin2LuaCompile`, which reads the same fragments for source inputs.
Task filters apply to both source arguments and fragment membership.
For a project named `seats`, `compileKotlinGame` writes
`build/lua/game/main/seats.klib`. The associated test compilation writes
`build/lua/game/test/seats-test.klib`. KGP passes associated outputs as
libraries and as `-Xfriend-modules` so tests can access internal declarations
without recompiling main sources.
Both compilation and linking participate in the Gradle build cache.

`LuaFrontendTest` registers tasks for `luaMain` and `luauMain` sharing
`luaCommonMain` and `commonMain`. It supplies common stdlib metadata from
`:kotlin-stdlib`, checks the embeddable compiler version against KGP and
invokes each task action. It checks an incompatible actual before compiling
the valid sources and running each script when interpreter paths are supplied.

Run `./gradlew :kotlin-gradle-plugin:functionalTest --tests '*LuaFrontendTest'`.
The Lua compile task takes its libraries
from the compilation's `compileDependencyFiles`. In the functional test,
`commonMain` supplies common metadata, `luaCommonMain` contributes a shared
library and each leaf supplies its own platform stdlib. Named links reuse
the resulting classpath. This bootstrap fixture explicitly supplies the
libraries it builds. A separate test uses the default stdlib dependency
with custom target names.

### Publishing KMP libraries

Apply `maven-publish` alongside `kotlin("multiplatform")`, set the group and
version, and configure a Maven repository. The standard KMP publication
uses the main KLIB of each Lua target. The KMP target artifact hook adds
the main compilation to `assemble` and publishes its packed KLIB directly,
including for targets without executables. Named executables and test binaries
are local outputs. Consumers depend on the root coordinate in `commonMain`
and use Gradle module metadata to select the matching KLIB. PUC Lua 5.1
and 5.3 share a variant. A producer named `server` and a consumer named
`lua` can therefore share a PUC library. The target name contributes to
the artifact ID, while the dialect attribute controls selection.

Lua links require the transitive KLIB graph, including implementation
dependencies. Keep Gradle module metadata alongside the Maven POM.

With KMP's opt-in UKLIB publication and resolution strategies, the root
archive contains separate `lua` and `luau` platform fragments. KMP selects
them by target kind, independently of local names. PUC Lua 5.1 and 5.3
consume the same `lua` fragment. Within a build, the matching UKLIB view
provides the compile task's packed KLIB directly.

### Kotlin test registration

At final link, `GenerateLuaTests` discovers member functions by the resolved
`kotlin.test.Test` annotation in the entry module. An explicit parameterless
`main` takes precedence. Dependency suites are never registered. KLIB
compilation preserves annotations so the linker needs no test sources.
The linker includes the test runtime before selecting its transitive helpers.

Following the JS test generator, the lowering emits suite and test calls with
ordinary closures. Each class test gets a new fixture. Object suites reuse
the object. Hooks run in declaration order, with `@AfterTest` in a finally
block around the test body. Ignored tests and suites report skips without
constructing fixtures. Use public or internal, non-suspending, parameterless
Unit methods and a visible no-argument constructor. Top-level test functions
are unsupported.

Build the two local assertion and runner KLIBs with
`./gradlew :kotlin-test:compileLuaTestLibrary :kotlin-test:compileLuauTestLibrary`.
For a standalone test, include the matching KLIB in `-libraries` alongside
common metadata and the platform stdlib. Compile to a script or pass the test
KLIB to `-Xinclude`. Run the script with the matching interpreter. The runner
emits TeamCity service messages and fails after reporting all failed cases.

In a KMP consumer using this build's published Kotlin artifacts, declare
the test dependency once. Gradle module metadata selects `kotlin-test-lua`
for both PUC versions and `kotlin-test-luau` for Luau.

```kotlin
kotlin {
    lua()
    luau()
    sourceSets.commonTest.dependencies { implementation(kotlin("test")) }
}
```

Put shared cases in `commonTest`. Run `luaTest` or `luauTest`, or use
`allTests`. The test link consumes the test compilation and its libraries,
independently of any application binaries. The tasks use KGP's `KotlinTest`
reporting and look for `lua5.1` or `luau` on PATH. Override the executable
with `-Dlua.test.lua5.1=/path/to/lua5.1` or `-Dlua.test.luau=/path/to/luau`.

Both presets participate in KMP's `testableTargets`. To add a filtered run, use
`lua { testRuns.create("smoke") { filter { includeTestsMatching("SumTest.*") } } }`
and run `luaSmokeTest`. Named runs share the target's linked test script,
with separate filters and reports. Each run participates in `allTests`.

Select a class or method with `./gradlew luaTest --tests 'SumTest.*'`.
Gradle passes filters to the runner at execution time, so changing a filter
does not require relinking. Standalone scripts accept repeated `--include`
and `--exclude` patterns, for example `luau tests.lua -a '--include=sample.*'
'--exclude=*slow*'`. Omit `-a` on PUC-Lua. Only `*` is a wildcard.
Exclusions take precedence and skipped fixtures never run their hooks.


### From a KMP target to an executable

| Stage | JVM | JS IR | Lua and Luau |
| --- | --- | --- | --- |
| KMP target preset | `KotlinJvmTargetPreset` | `KotlinJsIrTargetPreset` | `KotlinLuaTargetPreset` for each target kind |
| KMP compilation processor | `Kotlin2JvmSourceSetProcessor` | `KotlinJsIrSourceSetProcessor` | `KotlinLuaSourceSetProcessor` |
| Compile task | `KotlinCompile` | `Kotlin2JsCompile` | `Kotlin2LuaCompile` |
| Option translation | `KotlinJvmCompilerOptionsHelper` | `KotlinJsCompilerOptionsHelper` | `KotlinLuaCompilerOptionsHelper` |
| Build Tools API | `JvmPlatformToolchain` | `JsPlatformToolchain` | `LuaPlatformToolchain` |
| File-level recompilation | JVM incremental runner | `IncrementalJsCompilerRunner` | `IncrementalLuaCompilerRunner` |
| CLI pipeline | `JvmCliPipeline` | `WebCliPipeline` | `LuaCliPipeline` |
| Frontend and IR | JVM FIR and FIR-to-IR phases | Web FIR and FIR-to-IR phases | Lua FIR and FIR-to-IR phases using KLIB sessions |
| Library output | Classes packaged into a JAR | KLIB directory, packed for publication | Packed KLIB from `serializeModuleIntoKlib` and `KlibWriter` |
| Executable | JVM loads classes | `KotlinJsIrLink` | `KotlinLuaLink` loads the entry KLIB and dependencies through `LuaIrLinker` |
| Output layout | Class files | Whole program, per module or per file | CLI and Gradle write one script. Embedded `LuaProgram.generate` supports all three layouts |
| Test runs | `KotlinJvmTestRunFactory` | `KotlinJsTestRunFactory` | `KotlinLuaTestRunFactory` runs the same test link with independent filters |
| Publication | `KotlinJvmJarArtifact` | `KotlinJsKlibArtifact` | `KotlinLuaKlibArtifact` publishes the packed compilation output |

KMP creates each target's default test run through `CreateDefaultTestRunSideEffect`.
Lua runs use `KotlinTaskTestRun` and the shared test registry. The Lua task
selects the interpreter and passes test filters in the command-line syntax
of that interpreter. Each named application binary joins `assemble` through
`addToAssemble`. Only test runs depend on the test link.

`KotlinLuaSourceSetProcessor` uses `KotlinSourceSetProcessor` for lazy task
registration and standard dependency inputs. The shared processor registers
the packed KLIB in `classesDirs` for Lua. Friend compilations, links and
publication all consume that file. Source-set inclusion uses KMP's
`KotlinCompilationSourceSetInclusion`.

### Compiler resolution and Build Tools API

`KotlinPluginWrapper` supplies the version-matched compiler classpath to
`AbstractKotlinCompile`. KMP registers Lua compilations through
`KotlinCompilationProcessorSideEffect`. Source compilations and links use
`AbstractKotlinCompileConfig` for compiler plugins, friend paths and execution
settings. The Gradle compiler runner invokes `K2LuaCompiler` through the
configured Kotlin compiler execution strategy. The daemon selects the Lua
compiler for both PUC-Lua and Luau. Dialect selection remains a compiler option.

Gradle tracks each compilation and each named link separately. A change
to a binary option invalidates that link. With `--build-cache`, a missing
script can also be restored from the entry KLIB, dependency classpath,
compiler classpath and link options. Test links use the same task.
On a cache miss, Gradle can recompile changed sources using local KLIB history.
KGP passes the project directory as `-Xklib-relative-path-base` so the
shared IR serializer writes project-relative source paths. These paths are
also part of the cache key, including the source root. Sources outside the
project retain absolute paths in both the KLIB and the key. The same applies
when the project directory contains the CLI path list separator (a comma).
Standalone compilation preserves absolute paths unless a base is supplied.

**Build Tools API.** The experimental `LuaPlatformToolchain` provides
`luaKlibCompilationOperationBuilder` for sources and a packed KLIB destination,
and `luaLinkingOperationBuilder` for an entry KLIB and a script destination.
Both use the same generated Lua arguments for dialect and library paths.
Backend options such as DCE are available on the linking builder. The operation
owns the output path and entry module. The compiler and Build Tools implementation
must both include Lua support. KGP uses these operations by default. As with
JS and Wasm, `kotlin.lua.runViaBuildToolsApi=false` selects the standard
Gradle compiler worker without the Build Tools API.

**Incremental compilation services.** The CLI forwards the runner's lookup,
expect/actual and file mapping trackers to the shared FIR pipeline. During an
incremental KLIB compilation, the JS and Wasm helper `shouldGoToNextIcRound`
checks each source file's package metadata. If the runner requests a larger
dirty set, the phase stops before writing and leaves the previous KLIB intact.

For KLIB output the runner can supply previously serialized files through
`LuaIncrementalDataProvider`. The runner drops deleted files and the CLI
filters out the current sources. FIR resolves unchanged declarations with
`KlibIcData` and the common serializer combines their metadata and IR with
the new files. `LuaIncrementalResultsConsumer` records only recompiled files.
Each file also contributes its native requirements, including uses in private
bodies. Recomputing `lua_required_native_types` from the surviving contributions
keeps the manifest accurate without changing the KLIB format.

`IncrementalJsCompilerRunner`
requires `CommonJsAndWasmCompilerArguments` and selects a JS or Wasm compiler.
The Lua counterpart, `IncrementalLuaCompilerRunner`, uses the shared
`IncrementalCompilerRunner` loop and extends `IncrementalJsCache` with a
per-source native requirement set. Only the working directory belongs to the runner.
The CLI replaces the packed KLIB without cleaning its parent directory.
Build Tools API consumers can set
`LuaKlibCompilationOperation.INCREMENTAL_COMPILATION` with
`historyBasedIcConfiguration` on the KLIB builder. Supply a dedicated local
working directory, source changes and module history information. In-process
and daemon execution both use the Lua runner. Without that option the operation
compiles all sources. Linking remains a separate operation on complete KLIBs.

KGP enables incremental KLIB compilation by default. Set
`kotlin.incremental.lua=false` to disable it for both Lua and Luau.
`Kotlin2LuaCompile` passes Gradle input changes and module history through
the existing compiler runner. Common source edits can trigger a full rebuild
under Kotlin's KMP safety checks. With project isolation the module graph
service is unavailable (KT-80262), so dependency changes may also require
a full rebuild. The legacy in-process worker always compiles all sources.

## FIR session construction (1B.2a)

`prepareLuaSessions` in `compiler/cli` delegates to the shared KLIB session
builder. `FirLuaSessionFactory` registers the configured `LuaTarget` on
source and library sessions. Both dialects use the same Lua platform and
common checkers. `ForMetadata` keeps the shared imports and omits the dialect
even when the configuration contains one.

Run `./gradlew :compiler:tests-integration:test --tests '*LuaFirSessionTest'`.
The fixtures exercise session creation with no resolved libraries and
check the dependency from `luaMain` to `commonMain` using compiler module
inputs. They do not read source files, resolve built-ins or run Gradle
compilation tasks.

## Built-ins and frontend checks (1B.2b–c)

`LuaFirAnalysisTest` uses the common standard library KLIB built by the
repository. It checks the resolved `Int.minus` symbol in the seating
example, calls from Lua sources to common declarations and negative
diagnostics for both dialects. `LuaCompilerInvocationTest` exercises the
same frontend through the CLI, including common and platform source roots.

Common metadata supplies declarations for analysis. Lua platform KLIBs
supply IR for linking. The CLI selects the distributed platform library
by target when no explicit library list is supplied. KGP currently supplies
its library inputs separately.

## FIR-to-IR conversion (1B.2e)

Both dialects use `convertToIrAndActualize` with the common FIR extensions,
visibility converter and IR type system. `Fir2IrConfiguration.forKlibCompilation`
enables the upstream KLIB-oriented checks when `-Xverify-ir=error` is
requested. The result stays in memory. `DefaultBuiltIns` supplies the
descriptor built-ins for conversion while FIR reads common stdlib metadata.
`LuaManglerIr` uses common Kotlin IR signatures with no platform-specific
exports. Neither the signatures nor the descriptor setup define a Lua ABI.

`LuaFir2IrTest` inspects the resulting subtraction and checks that the
call to `reservationCount` in common code references the actual function
symbol. `LuaFrontendTest` exercises this example through the KMP fixture
with IR verification enabled. An incompatible actual must still fail
during frontend checking.

## Initial shared lowering (1B.3)

`LuaBackendContext` implements Kotlin's `LoweringContext`. Lowering and
code generation share one `BackendLuaSymbols` instance. It implements
`PreSerializationKlibSymbols` and resolves runtime declarations on demand
so the type-alias pass works with common metadata alone. The context uses
`KlibSharedVariablesManager`. Passes that need shared variable boxes,
exception helpers or coroutine intrinsics still require the corresponding
runtime declarations and execution support.

Both dialects run the ordered `ModuleLoweringPass` list in
`LuaLoweringPhases.kt`. Create each pass per compilation and add a box case
when extending this list. IR verification runs after each pass when enabled.
The first pass runs Kotlin's `StripTypeAliasDeclarationsLowering` on the
actualized module. Type aliases have no executable declaration. The seating
test checks that `SeatCount` disappears while the parameter and result
remain `Int` and the call still targets the actual function. The post-pass
validator honors `-Xverify-ir` and the common checker selection flags.

Library compilation serializes type aliases before this executable-only
pass. The CLI tests consume an alias from a KLIB on both dialects.

## Lua syntax and printing (1B.4a)

`:lua:lua.ast` represents a small subset of native Lua syntax independently
of Kotlin IR. `LuaPrinter` prints a block or expression for an explicit
`LuaTarget`. Blocks support local functions, initialized locals, calls and
a final return. Expressions include names, literals, indexing, calls, unary and binary
operators. `LuaSingleResult` forces a call to yield one value where Lua
would otherwise expand multiple results.

The printer preserves grouping, including right-associative power and
concatenation. It accepts native floor division only for Luau. Kotlin Int
division truncates toward zero via `math.modf`, wraps the quotient to 32
bits and uses `math.fmod` for dividend-signed remainder. Names must already be
valid portable ASCII identifiers. The backend will allocate names and
handle collisions. String literals take bytes and use fixed-width decimal
escapes for non-printable and non-ASCII bytes. The backend copies literal code units
directly into compact string storage, preserving isolated surrogates.

Run `./gradlew :lua:lua.ast:test` for the printer tests. To include syntax
and execution checks, supply an absolute directory containing `lua5.1`,
`luac5.1`, `lua5.3`, `luau` and `luau-compile` (or symlinks to them).

```bash
./gradlew :lua:lua.ast:test -PluaTestTools=/absolute/path/to/tools
```

The fixture builds the seating function directly from AST nodes. It checks
the printed result on both VMs, round-trips every byte and tests call
arity.

## Executable subset (1C.2)

An executable has one parameterless `Unit` main. Top-level functions accept
ordinary parameters and can return `Int`, `Boolean`, strings, `dynamic`
or `Unit`.
Both block and expression bodies work. The subset includes direct calls,
`println`, local `val` and `var` declarations, assignment and integer
`+=`, `-=`, prefix and postfix `++` and `--`.

`LuaIntrinsics` recognizes operations by Kotlin IR symbol. It maps integer
equality and ordering and Boolean negation to Lua operators. Addition,
subtraction, negation, increment and decrement use a bias and modulo to normalize their
results to signed 32 bits (KL-022). The intermediate values are exact in
binary64. Multiplication splits the operands at 16 bits and omits the
high-by-high term, which vanishes modulo 2^32. The remaining partial
products and sum fit exactly in binary64 before signed normalization.

`IrModuleToLuaTransformer` tracks locals by symbol. Like the JS block
decomposer, it uses the common IR `isPure` check to decide which arguments
must be saved before evaluating a later argument. The JS pass itself
requires a JS backend context and JS runtime symbols.

FIR represents `if`, `&&` and `||` as `IrWhen`. As in K/JS, the transformer
builds an `else if` chain from the last branch and recognizes Boolean
short-circuit origins. It emits Lua `and` and `or` for expression operands.
If the right operand requires statements, those run inside the selected
branch. A general value-producing `if` assigns to a temporary so a selected
`false` survives. A branch can also end in a direct return.

`LuaLoopTranslator` emits `while` and translates `do…while` to Lua
`repeat…until` with the condition inverted. As in the K/JS block decomposer,
condition statements execute at each test, including after a `continue`
in a post-test loop. An unconditional exit skips the test.

Both dialects use the same structured jumps. Only loops targeted by a
`continue` need an inner `repeat…until true`. Breaking out of that block
continues the loop. A separate flag distinguishes a real `break` when
needed. For labeled jumps the compiler uses the target IR loop to identify
which intervening loops must exit. A `do` body's locals stay in scope for
the condition even when the body needs the inner block.

Calls evaluate supplied arguments in written order, including reordered
named arguments. A standalone call discards its results. A typed `Unit`
return evaluates its operand for effects and emits a bare Lua return.
When a Kotlin expression needs the value, the caller evaluates its effects
and supplies the non-null stdlib singleton (KL-030). With the runtime
linked, function adapters also return that singleton through erased
`FunctionN.invoke` results. Materialization requires the runtime KLIB.

Dynamic parameters, locals and results use native Lua values. As in K/JS,
the backend distinguishes IR member reads, indexed reads and invocations.
Both `obj.foo` and `obj["foo"]` read the native key `"foo"`, including when
the name is a Lua keyword. Numeric keys stay unchanged. The compiler
resolves the callable once before evaluating arguments. Neither call form
passes an implicit receiver. For example, with `val s: dynamic = "abcd"`,
`s.sub(s, 2, 3)` returns `"bc"`.

### Dynamic operators (1C.63–65)

A dynamic left operand selects Lua equality and ordering, including native
metamethods. Identity uses `rawequal`. Typed left operands keep Kotlin
equality even with a dynamic right operand. Each operand supplies one value.
Dynamic arithmetic emits Lua `+`, `-`, `*`, `/`, `%` and unary minus. Division
and modulo retain native semantics. Discarded results still run metamethods.
Only nil and false are falsy. Dynamic `&&` and `||` preserve the selected
operand and evaluate the right side lazily, including its temporaries.
An implicit conversion to Boolean materializes a Boolean. Elvis tests nil.

### Dynamic inputs (1C.66)

Implicit dynamic casts trust the supplied value and consume one result.
Implicit imports of unsigned magnitudes recover their signed storage bits.
Unsigned boxes unwrap to the corresponding typed storage. A nullable Boolean preserves nil and false.
Explicit casts and type checks still use Kotlin classifiers, so a plain
Lua number does not satisfy `is UInt`.

### Dynamic results (1C.5)

A dynamic return forwards the producer's results, including through a
selected conditional branch. Storage and each ordinary argument select
one result (KL-016). A destructuring declaration binds positions from
one evaluation. The backend recognizes the synthetic destructuring
variable by its symbol and uses the generated component indices to keep
gaps. For example, `val (start, _, text) = s.find(s, "(bc)")` binds the
first and third native results. Explicit member calls remain ordinary calls.

`Fir2IrExtensions.convertDynamicSpreadArgument` defaults to the converted
argument. Lua wraps the operand in an `IrComposite` marked
`LuaStatementOrigin.DYNAMIC_SPREAD` before FIR-to-IR flattens the argument
list. The CLI round-trip test verifies this marker across a Lua KLIB
boundary. Preservation through inlining remains unverified.

A single trailing spread of a call can use Lua's native final argument
expansion. For mixed spreads, `LuaArgumentBuffer` appends each group in
written order and uses `select("#", ...)` and an explicit `unpack` bound
to preserve zero results and trailing nils. The buffer is private to that
call.

### Dynamic iteration (1C.8)

A `for` over a dynamic expression uses native generic iteration in both
dialects. For example, this code prints the first and third captures.

```kotlin
val s: dynamic = "a1b2"
for ((letter, _, digit) in s.gmatch(s, "(%a)()(%d)")) {
    println(letter)
    println(digit)
}
```

The generic-for header evaluates the source once and takes the iterator,
state and initial control directly from the expression. A stored dynamic
value already holds one result (KL-016). Each step binds native results by
position, including gaps. Only a nil first result terminates iteration.

As in Kotlin's `ForLoopsLowering`, the backend recognizes the synthetic
`FOR_LOOP` block and iterator variable. The common `HeaderProcessor`
expects a typed iterator call. Lua recognizes the dynamic invocation
instead and recovers its receiver before emitting the synthetic calls.
The original inner while remains the target for labeled jumps.
Destructuring uses the same component positions as dynamic declarations.
Explicit method calls and typed iteration do not use this translation.

### Numeric iteration (1C.9)

Direct loops over the standard `Int` operations `..`, `..<`, `until` and
`downTo` emit native numeric loops on both dialects. For example,
`for (i in 1..10)` becomes `for i = 1, 10 do`. Descending loops use a
step of −1. The header evaluates the bounds once in Kotlin argument order.
Labeled jumps use the same loop frames as dynamic iteration.

The common range handlers require a full `CommonBackendContext` and
`ForLoopsLowering` constructs while-based IR. Lua matches the standard
operations on the original IR header so the printer can emit numeric
`for` directly. An exclusive end becomes an inclusive limit by subtracting
one in Lua. Both VMs represent the full Int range and the extra termination
step exactly. In particular, an exclusive end of `Int.MIN_VALUE` stays
below every possible starting value. This reasoning does not extend to Long.

Direct Int progressions support chained `reversed()` and checked
`step` calls. A final step goes straight into the numeric loop. Before a
reversal or another step, align the last element to the previous stride.
For example, `(1..10 step 2).reversed()` starts at 9, and
`(1..10 step 4) step 3` visits 1, 4 and 7. Bounds are captured in source
order before swapping or reusing them.

Each `step` validates its stride before evaluating the next one.
A nonpositive stride throws `IllegalArgumentException` even for an empty
progression. Positive constants need no validation or runtime dependency.
Stored Int progressions still require separate lowering.

### Kotlin iterator loops

For ordinary iterables, keep the iterator local and the `while` loop
from FIR-to-IR. Only `hasNext()` decides whether to advance. A null or
false result from `next()` is a Kotlin element. Direct array loops use
the logical length and visit holes, including trailing nulls.

Explicit `Array<T>.iterator()` calls use a stdlib iterator with an
independent cursor. It checks the logical length even without implicit
range checks and reads elements at advancement time. Link the factory
only for explicit calls, keeping direct array traversal allocation-free.

### Dynamic writes (1C.10, 1C.67)

Simple assignments such as `obj.name = value`, `obj.child.end = false`
and `obj[key] = value` use the same native keys as reads (KL-031).
The backend saves the receiver and computed key before evaluating the
right-hand side. It emits a single indexed assignment without reading the
destination. Lua applies `__newindex` normally. A dynamic call supplies one
value (KL-016). A literal `null` writes `nil`, deleting an ordinary table entry.

The CLI and KMP tests supply tables from a Lua harness in the same chunk
as the generated functions. This exercises native mutation without defining
a Kotlin table constructor or export convention. Compound updates on dynamic locals, members
and indexed slots save the target and read its value before evaluating the
right operand. Prefix and postfix updates return the new or old value
respectively, without rereading the slot after `__newindex`.

### Protected calls and error identity (KL-038)

`throw` passes an existing `Throwable` or dynamic payload to `error(value, 0)`.
The level argument suppresses a new source prefix and adjusts a dynamic call
to one result. Native errors keep their original value, including false and
nil. Ordinary calls outside a protected region have no extra wrapper.

`LuaExceptionTranslator` lowers a synchronous `try` with ordered catches,
a finalizer, or both. A local function receives the status and remaining
results of `pcall`. On success it forwards all results, including trailing
nils. On failure the catch runs outside the original protected call. Where
cleanup is required, an outer protected call also covers the handler.
Cleanup runs before forwarding the pending results or rethrowing the
original error. An error from cleanup supersedes the pending outcome.

A return, break or continue can leave a protected region. Record its
destination separately from errors and ordinary results, run cleanup,
then resume the exit in the enclosing scope. Nested protected regions
propagate the exit until the target is reachable. Dynamic returns crossing
this boundary preserve result count with an explicit-length buffer.
A Kotlin `Throwable` captures a traceback at construction when
`debug.traceback` is available. `stackTraceToString()` also reports causes
and suppressed exceptions when native frames are unavailable.

### Intrinsics and runtime helpers (1C.6)

The CLI and KMP share a code generation phase that creates
`BackendLuaSymbols` from the IR built-ins and FIR-to-IR declaration finder.
It resolves `println()` and `println(message: Any?)` from the common
declarations in `libraries/stdlib/common/src/kotlin/ioH.kt`.
`LuaIntrinsics` matches calls by IR symbol. A user function with the same name remains a
normal Kotlin call. The current console mapping uses native `print` for
the executable subset. Full Kotlin formatting still needs library support.

`LuaBuiltIns` names native globals supplied by both interpreters.
`LuaRuntime` builds private Lua AST declarations on demand. Nominal
membership checks use a script-local helper.

### Linked runtime helpers (1C.19)

Build the Lua standard libraries with `:kotlin-stdlib-lua:assemble`. Supply
common metadata and exactly one target KLIB from `libraries/stdlib/lua/build/libs`
to both library producers and final links.

| Target | Artifact | Gradle configuration |
| --- | --- | --- |
| PUC Lua (5.1 and 5.3) | `kotlin-stdlib-lua.klib` | `distLuaKlib` |
| Luau | `kotlin-stdlib-luau.klib` | `distLuauKlib` |

Run `./gradlew :kotlin-stdlib:publish` to publish the standard library to
the local Maven repository under `build/repo`. Like Wasm, Lua uses Gradle
module metadata on `org.jetbrains.kotlin:kotlin-stdlib`. Its `available-at`
entries select `kotlin-stdlib-lua` or `kotlin-stdlib-luau` according to
the compilation's platform and dialect attributes. Both PUC versions
use the same variant. Each variant supplies the platform KLIB and common
FIR metadata (classifier `metadata`) at the same version. Consumers using
only Maven POMs must request both artifacts explicitly.

Each target compiles the shared sources directly. No target library depends
on another. Only the Luau build includes the `luau/` declarations.
The runtime includes the exception hierarchy and the
Kotlin implementation of `kotlin.lua.internal.appendResults`. The linker
resolves that declaration by signature. Code generation emits it on use.

Kotlin vararg calls with dynamic spreads and native calls with non-final
or conditional dynamic spreads need this library. Native code packs the
open result list into a KArray with `{...}` and `select("#", ...)` before
the Kotlin helper appends the values. Packing is independent of the helper
so there is no recursion. Ordinary arguments and typed array segments use
direct writes. A single trailing dynamic call can still expand directly
without the runtime. The compiler diagnoses missing runtime symbols.
Automatic distribution and publication of the runtime remain pending.

### Script layout

Symbols receive local names independent of source spelling. Callees usually
precede callers. Direct recursion uses Lua's `local function` binding.
For mutual recursion the compiler declares the captured local before the
first caller and defines the function in that same slot before invoking
`main`. Top-level functions use local bindings. The compiler
emits the complete program even if the host VM cannot load all its locals
or captures. No function bodies are split to accommodate VM limits.

Default arguments, general typed iteration, general `when` matching, general
string operations and general library calls are outside this subset. The executable example
uses the arithmetic part of the seating example. Its `require` guard and
export contract still need runtime and interop support.

### Dead code elimination

Pass `-Xir-dce` at the final executable or library link to omit unused
declarations. Gradle binaries can pass it through `compilerOptions.freeCompilerArgs`.
Development output is unchanged by default. KLIB serialization retains
declarations for downstream consumers.

After inlining, the Lua backend follows references and types from the main
function, Lua exports and implicit runtime entry points. It keeps a reachable
class together with its dispatch table, including inherited aliases and
metamethods. Property accessors share the lifetime of their backing storage.
A reachable file initialization guard retains the initializer and its effects.

A second pass traces generated Lua names from the entry block and observable
setup. This removes runtime helpers and metatables pulled in by conservative
IR roots. It runs before partitioning so whole-program and split output use
the same definitions. It does not split functions or guarantee that a large
live program fits the Lua VM's limit on active locals.

### Output granularity (1C.110)

The backend uses Kotlin/JS's `JsGenerationGranularity`, `JsArtifactProducer`
and `PerFileGenerator` from `:js:js.config`. Lua supplies the definitions,
runtime setup and entry point. The granularity is explicit and independent
of dialect, source size and VM limits. No mode splits a Kotlin function.

| Granularity | Linked output |
|---|---|
| `WHOLE_PROGRAM` | One script, as used by the CLI and KMP tasks. |
| `PER_MODULE` | One artifact per linked module, with the main module last. |
| `PER_FILE` | One artifact per module, package and source basename. Matching files within a module share an artifact. |

For an embedded compilation without an output path, construct
`LuaCliPipeline(performanceManager, generateInMemory = true)` and use
`executeAndReturnPipeLineArtifact`. On success, read `program` from the
`LuaBackendPipelineArtifact` and call `generate(granularity)` to obtain ordered
outputs from the same link. In the two split modes each output returns
a function. Invoke these functions in order with one fresh private table
per program. The first sets up shared runtime state and class identities.
The last installs inherited aliases and calls main or returns the public
library table. File initialization remains lazy (KL-039).

These artifacts are parts of one link. Their logical names do not specify
loader paths or native exports. A deployment chooses how to load them.
Standalone and Gradle builds still write a single script. Selecting a
multi-file output directory, tracking it as a Gradle output and resolving
native modules remain separate packaging work.

### Lua libraries (1C.111–120)

For script output the CLI and KMP compiler task use the same entry point
selection. A single parameterless `Unit` main runs the program. Without
a main, named root exports produce one flat module table (KL-027).
A script needs a main or an export. A `.klib` output always
serializes Kotlin declarations and IR, including binary export annotations.
Linking a dependency does not automatically re-export its API.

With the Lua runtime KLIB on the library path, compile this file to
`geometry.lua` and place the consumer alongside it.

```kotlin
package geometry

import kotlin.lua.LuaExport
import kotlin.lua.LuaName

@LuaExport fun area(width: Int, height: Int = width) = width * height
@LuaExport @LuaName("scale") var factor = 1
@LuaExport val doubled get() = factor * 2
```

```lua
local geometry = require("./geometry")
assert(geometry.area(3) == 9)
geometry.scale = 4
assert(geometry.getDoubled() == 8)
```

Public, non-external top-level functions, properties, ordinary classes,
interfaces and objects can opt in.
Use `@file:kotlin.lua.LuaExport` before the package declaration to select
these declarations throughout the file. Exclude individual declarations
with `@LuaExport.Ignore` before resolving keys. An ignored declaration
cannot also request an explicit export. Use exclusions for inline and
suspend functions until they have native entry points.

`@LuaName` supplies a literal key without requesting export. Keys must be
unique across packages and overloads. Call functions with dot syntax and
pass extension receivers explicitly. Omitted trailing defaults use Kotlin
providers in order. An explicit nil occupies a position. A vararg takes
one required Kotlin array. Dynamic returns retain their full result list.

With `@LuaOverloads`, each shorter call omits the rightmost remaining
defaulted parameter, even before required parameters. For example,
`fun score(base: Int = 10, points: Int?, bonus: Int = 5)` accepts
`score(3)` with `points = 3` and both defaults. Only the argument count
selects a mapping. The annotation alone does not request export.

Stored top-level properties use field syntax. A module metatable
forwards reads and writes to guarded Kotlin accessors, so these virtual
fields are absent from `rawget` and `pairs`. Computed, delegated and custom
properties expose getter and public setter functions. Rename all exported
operations together using `@get:LuaName` and `@set:LuaName`. Retrieving a
function handle leaves its file initialization pending (KL-039).

Use `@LuaExport.Default` on a single top-level function to return that
function directly. Loading the library does not call it. Its defaults,
argument conventions and return values match a named export. The linker
rejects multiple direct exports and mixtures of named and direct exports
across the root module, before choosing an output granularity.

### Class and singleton exports (1C.121–130)

```kotlin
@LuaExport
class Ticket(val id: Int, var age: Int? = null) {
    fun hasAge() = age != null
    companion object {
        @LuaStatic fun issue(id: Int) = Ticket(id)
        @LuaStatic var limit = 10
    }
}
```

```lua
local ticket = api.Ticket.issue(42)
api.Ticket.setLimit(5)
assert(api.Ticket.Companion.limit == api.Ticket.getLimit())
assert(rawequal(getmetatable(ticket), api.Ticket))
assert(not ticket:hasAge())
ticket.age = 7
assert(ticket:hasAge() and api.Ticket(1).id == 1)
```

The public class table is the protected identity of an instance. Its
public primary constructor accepts Kotlin defaults. A private or ignored
constructor leaves the table non-callable. The shared instance metatable
holds methods and hooks. Use colon syntax to pass the receiver. Eligible
public operations participate automatically. Exclude a declaration with
`@LuaExport.Ignore` or resolve competing names with `@LuaName`. Override
chains keep inherited aliases, including across linked KLIBs. Only the
root module contributes top-level keys.

A final stored instance property with default access uses its field key
directly. Assigning nil removes the key. Accessor contracts survive final
overrides. An inherited field satisfying a new interface obligation keeps
its storage and gains bridges to it. The linker checks field, accessor and
method names together and reserves Lua protocol keys.

Named objects initialize on access. A direct object export returns the
singleton at load time. A direct class export returns the class table.
Reading the companion, constructing the class and calling a static
forwarder share one initialization guard. Unrelated lookups and reading
a forwarder leave it pending. Success stores the companion on the class
and removes the first-read hook. Failure is remembered without publishing
the partial instance.

On an exported companion member, `@LuaStatic` adds a receiverless class
function. The original `Ticket.Companion:issue(42)` remains available.
Property forwarders share companion storage and honor accessor aliases
and setter visibility. A static `invoke` adds only `Ticket.invoke`.
The class call still uses its public constructor, if any. A callable
companion does not confer its function interface on the class or instances.

### Factories, operators and enum entries (1C.131–135)

```kotlin
@LuaExport enum class Size(val seats: Int) { SMALL(2), LARGE(8) }

@LuaExport class Group(val count: Int) {
    @LuaName("ofSize") constructor(size: Size) : this(size.seats)
    operator fun plus(other: Group) = Group(count + other.count)
    operator fun compareTo(other: Group) = count - other.count
}
```

```lua
local small = api.Group.ofSize(api.Size.SMALL)
local large = api.Group(8)
assert(small < large and (small + large).count == 10)
```

A public secondary constructor on an exported concrete class needs an
explicit `@LuaName` to supply a receiverless factory. Factories share
the class namespace with companions and static forwarders. Delegation
initializes one instance. Only the primary constructor controls class calls.

An exported member operator can supply `+`, `-`, `*`, `/`, `%` or unary
minus alongside its named method. Renaming a method preserves the hook.
Exclude competing overloads with `@LuaExport.Ignore`. A right-hand
fallback must still have a valid Kotlin receiver on the left. Self-type
`compareTo` contracts share ordering hooks across overrides. Heterogeneous
ordering remains a named method. Ordinary `get`, `set` and `invoke`
methods do not opt instances into native indexing or calls.

An exported enum exposes its singleton entries as class fields after
successful initialization. Entry-specific overrides and ordinal ordering
work across the same enum. Kotlin `values()` and `valueOf()` use the same
instances. This does not export the generated enumeration functions.

Single-field value classes use the class representation at erased, nullable
and explicit class export boundaries. A boxed value with a null payload is
distinct from a missing box. The backend can remove a simple construction
followed only by underlying property reads, including through an immutable
local. Initializers, companions and generic wrappers stay on the class path.
Multi-field value classes, inline function and suspend exports, and publication
remain open.

### Classes and instance members (1C.11)

The script backend accepts ordinary final classes with a public primary constructor,
stored properties, custom accessors, initializer blocks and instance methods.
A class can come from source or a linked Lua KLIB. For example:

```kotlin
class Counter(var value: Int) {
    init { value++ }
    val next get() = value + 1
    fun increment() { value++ }
}

fun main() {
    val counter = Counter(1)
    counter.increment()
    println(counter.next) // 4
}
```

`LuaClassGenerator` declares the class table and self-indexing instance
metatable before translating bodies (KL-017). Calling a concrete class allocates
one state table and installs its metatable. A public primary constructor uses
the shared class call hook. Secondary and non-public constructors call the
selected initializer directly. Delegated constructors reuse that same receiver.
The IR instance initializer call runs property initializers and init blocks in
declaration order before the delegating constructor bodies resume. Method calls use colon syntax when possible.
Final stored properties with default accessors and no overrides use fields.
The linker can regenerate internal names from IR. Kotlin visibility does
not imply Lua export. A source name, even a Lua protocol name, is only a
hint when allocating internal keys. The `Any` protocol reserves `equals`,
`hashCode` and `toString` even for unexported classes (KL-019). Other stable native names
require explicit exports (KL-035, KL-037, KL-046).
Class tables and shared helpers count toward the chunk's 200-local limit.

All emitted classes share one `__eq` function that calls `self:equals(other)`
(KL-019). The default `Any.equals` method uses `rawequal`. Typed `===` keeps raw
identity. Kotlin `==` dispatches on a non-null left operand even when Lua
would skip `__eq` (1C.68). Erased receivers use the protected Kotlin class
to find the implementation without triggering a foreign table lookup.
Foreign tables use native `==`, including eligible `__eq` handlers. A foreign
field named `equals` has no special meaning. Comparing nullable and non-nullable
`Int` values uses native `==` and `~=`, with `nil` representing null.

Overridden `hashCode` methods remain virtual through `Any`, nullable and
generic receivers (1C.69). Erased table hashing reads `value.hashCode` once,
including `__index`. A function receives the table and supplies its first
result. Other values use identity hashing. Foreign tables with a shared
`__eq` must provide compatible hashes for Kotlin collections. This foreign
table convention is experimental. A qualified `Any.hashCode` uses the existing
weak-key identity hash. A null receiver of `Any?.hashCode()` hashes to zero.

### Object strings (1C.70)

A shared native `__tostring` bridge invokes the virtual Kotlin `toString()`
and returns the resulting string’s standard UTF-8 encoding. Kotlin interpolation
converts each operand before evaluating the next. Nullable Kotlin values
spell null as `"null"`. Numeric boxes use their own exact formatters.
A qualified call to `Any.toString()` bypasses the override and uses an
identity label. This spelling is internal to the current implementation.

**Question for the Kotlin community.** Should the shared standard library
use `Duration.toString()` to format infinity in the unit overload on
every platform, independently of how `Double.toString()` spells it?
KL-022 lets native numbers use the VM’s `tostring`, which can produce
`inf` and `-inf`. Both duration overloads promise `Infinity` and
`-Infinity` without a unit. In this fork the shared implementation in
`libraries/stdlib/src/kotlin/time/Duration.kt` delegates infinite values
to the no-argument overload. This keeps the result parseable on Lua
and leaves finite rounding and native number formatting unchanged.
`DurationTest.parseAndFormatInUnits` checks both signs and the round trip.

### Data classes (1C.71–72)

Ordinary data classes use the same constructors, storage and dispatch as
other classes. FIR-to-IR supplies the bodies of missing object methods.
Only primary constructor properties participate. Generated equality on
floating-point properties distinguishes signed zeros and equates NaNs.
Array properties compare by reference, while generated hashing and text
use their shallow contents, including nulls up to the logical length.
Data objects (1C.73) use the singleton initialization guard and generated
type-based equality, hash and name. Explicit and inherited final methods
retain their ordinary dispatch.

Generated `copy` and `componentN` use ordinary Kotlin calls, including
when consuming a class from a dependency KLIB. Omitted copy arguments
read current properties from the receiver. Copies are shallow and named
arguments retain Kotlin evaluation order. Typed destructuring uses the
generated components, independently of native Lua multiple returns.

### Inheritance and virtual dispatch (1C.12)

Classes can extend an open or abstract class and implement Kotlin interfaces
from source or a Lua KLIB. The most-derived metatable is in place before
base initialization. A delegated constructor receives the same instance,
so virtual calls from a base initializer can reach an override before the
derived fields have been initialized.

The backend visits supertypes first. After installing method bodies it copies
references to inherited implementations selected by Kotlin IR fake overrides,
including interface defaults. A qualified `super` call invokes the selected
body directly with the current receiver. A call selecting `Any.equals`
uses `rawequal` directly.

Kotlin declarations determine override relationships. Each new virtual
operation receives a dispatch key. An override joining several operations
installs the same function under all their keys. Field storage has its own
keys, allocated alongside method keys because Lua looks up both on the
same receiver.

A property declared as an override keeps its inherited accessor contracts
(KL-018). A subclass can also satisfy an interface with a final field it
inherits from a base class. In that case the backend uses the original
field's default getter or setter as a bridge for each required operation.
Concrete accesses still use the same field directly. No value is copied.

These dispatch bindings are internal. Explicit native exports are described above. External interfaces describe native
values separately from Kotlin's nominal interface hierarchy.

Sealed classes and interfaces (1C.74) use the same nominal checks as open
classes. Non-inner nested types have their own class tables. FIR checks
exhaustiveness. A missing branch at runtime raises `NoWhenBranchMatchedException`
from the runtime KLIB.

### Inner classes (1C.78)

An inner constructor receives its enclosing instance as the dispatch
receiver. Store it before superclass initialization in a private field
owned by the declaring class. Constructor defaults use the parameter
directly. Methods and closures follow the enclosing instance chain.
Ordinary nested classes require no outer field.

### Local classes and object expressions (1C.79)

After inlining, common local declaration lowering makes captures explicit
and lifts classes out of executable bodies. Generated capture fields use
private storage keys. Each evaluation constructs a fresh instance, even
when the expression has no captures.

Mutable captures (1C.80) use common shared-variable lowering before
lifting. A runtime KLIB supplies the generic internal SharedVariableBox.
Local classes, named local functions and lambdas in the same body share
one cell per captured variable. Lambda-only bodies retain Lua upvalues.

### Delegated properties (1C.81, 1C.84, 1C.89)

Keep the initializer and accessor calls resolved by FIR, including
`provideDelegate`. Store the delegate in private instance storage. The
compiler-generated property reference uses one private token per declaration
on the class table, supporting identity and `KProperty.name`. This does not
implement general reflection.

Local delegates use the common declaration passes to lift accessors while
keeping delegate construction in the original scope. A script-local table
shares metadata by declaration across accessor calls and escaped closures.
As in Kotlin/JS, the local reference implements `KProperty0` or
`KMutableProperty0`. Calling its getter or setter through reflection throws
`UnsupportedOperationException`. Ordinary access still calls the delegate.
Top-level delegates use that same table. Their initializer and any
`provideDelegate` call participate in file initialization.

### Top-level properties (1C.87)

Compile file-level getters and setters as ordinary functions, including
extension accessors. Allocate private backing slots by field symbol in
one script-local table. A missing slot represents Kotlin null or the
uninitialized state checked by lateinit lowering.

### File initialization (1C.88)

Under KL-039, gather non-const backing field initializers in file order.
Insert a guard at each top-level function and accessor entry before
inlining. A direct lateinit probe from a class also enters the guard.
Remove the pending initializer before executing it so recursive access
sees the state established so far. Record failure before classifying the thrown value and
never retry. File state is private to the linked script.

### Late initialization (1C.83)

Use common lateinit lowering before inlining and capture analysis. Member
getters and local reads call the linked runtime thrower on uninitialized
access. A member `::property.isInitialized` probe reads storage directly,
even if the probe occurs before the declaration.

### String addition (1C.85)

Resolve the Kotlin String member and nullable receiver extension by symbol.
Use the same ordered conversion as string templates, including single-result
adjustment and Kotlin null handling. User-defined operators keep ordinary
dispatch.

### Object declarations and companions (1C.31)

Under KL-039 each linked object declaration owns its initialization state
on its internal class table. First access allocates the instance and records
it before running the initializer under `pcall`. Recursive reads reuse that
instance. A failed file, companion, object or enum initializer propagates a
Kotlin `Error` unchanged and wraps any other first failure in
`ExceptionInInitializerError`. The unchecked cause preserves native values,
including `nil` and `false`. Later accesses throw `NoClassDefFoundError`.
Only the failed state is retained. Ordinary constructors and lazy delegates
do not acquire this failure state.

Constructing the enclosing class enters the same guard as reading its
companion. Regular nested objects initialize independently. The shared
accessor is emitted only for programs with objects. Yielding across
initialization remains separate work.

### Enum classes (1C.75–76)

The first entry or companion access initializes the entries in declaration
order, followed by the companion. A private table uses the singleton guard
to preserve identity, recursive access and failure state. Each instance has
a name and a zero-based ordinal before its Kotlin initializer runs.

Entry-specific subclasses share ordinary virtual dispatch. Ordering uses
ordinals. `values()` returns a fresh Kotlin array and `valueOf(name)` uses
the declared name even when `toString()` is overridden. Invalid names throw
`IllegalArgumentException`. For a concrete enum `E`, `E.entries` and
`enumEntries<E>()` share the same immutable `EnumEntries` list.

### Nominal type checks and safe casts (1C.13)

Use one class table per linked classifier, including generic classes and
interfaces. FIR checks type arguments and substitutions. Runtime tests such
as `value is Cell<*>` use the classifier alone. No type arguments are stored
on instances or inferred from the values of their fields.

An `Any` or `Any?` parameter can carry values from the executable subset.
Use `is`, `!is` and `as?` with a linked Kotlin class or interface. Nullable
targets accept null. Smart casts reuse the frontend's proof. A safe cast
evaluates its operand once and returns the original value or null.

The linker provides one class symbol per classifier. For each tested
classifier the backend uses Kotlin IR's subtype relation to mark matching
concrete instance metatables, including transitive interfaces. The key is
the classifier table itself. Names and member shapes do not establish
membership. The script-local `isInstance` helper checks the protected
class and its private metatable key before looking up the marker on the
receiver. This avoids invoking ordinary foreign tables' lookup hooks.
These checks assume intact compiler-owned tables and are not a security
boundary against native code.

External interface casts, native implementations
of exported interfaces and reflection remain out of scope.

### Throwable runtime and throwing casts (1C.14)

Build the Kotlin exception hierarchy as an ordinary Lua KLIB. Supply the
same KLIB alongside common metadata on either dialect, including in the
KMP compilation libraries. Platform declarations precede common metadata
regardless of input order. Runtime provisioning is still explicit.

```sh
./gradlew :kotlin-stdlib-lua:assemble
runtime=libraries/stdlib/lua/build/libs/kotlin-stdlib-lua.klib
kotlinc-lua -lua-target 5.1 -libraries "$metadata:$runtime" -output main.lua Main.kt
```

Typed catches use nominal class membership in source order. A dynamic
catch accepts any remaining Lua payload. An unmatched failure propagates
unchanged. Message and cause are ordinary Kotlin properties.
Throwing casts to linked classes and interfaces return
the original value on success, throw `NullPointerException` for null at
a non-null target and `ClassCastException` for other mismatches.

### Runtime checks (1C.15)

With the same runtime KLIB, `!!` checks a single evaluated operand against
nil and preserves false. The one-argument standard library `require` and
`check` calls throw `IllegalArgumentException` and `IllegalStateException`
respectively. The common `Preconditions.kt` supplies lazy messages,
`requireNotNull`, `checkNotNull` and `error`. The linker resolves common
constructor references to the corresponding Lua overload by signature.

`Result` preserves successful null and false values. `runCatching` catches
Kotlin throwables. A raw Lua failure can still reach a dynamic handler.

### Generic arrays (1C.16)

Generic Kotlin arrays use one shared KArray metatable per script. The raw
field `n` fixes the logical size. Native reads of `size` expose that count
and ordinary writes to `size` fail. Absent in-range keys represent null,
including trailing holes. Native callers must preserve `n` and the metatable.

`arrayOf` accepts individual elements in evaluation order. `arrayOfNulls`
checks for a negative size and requires the runtime KLIB. Kotlin reads and
writes use key `i + 1`. Dynamic indexing keeps native keys.

`LuaArrayRuntime.element` translates a Kotlin index once. Numeric loops,
spreads and bulk copies use `LuaArrayRuntime.slot` with physical keys from
one through `n`. Primitive arrays share this layout and retain distinct
metatables. FloatArray and DoubleArray constructors emit floating zero
for uninitialized elements so an integer-aware VM preserves the category.

### Sharing array storage (KL-013)

`LuaTable.asArray(size)` adopts a mutable plain table in place. Without an
explicit size it uses the packed `n` or counts consecutive non-nil keys
from one. A missing slot within the fixed length represents null.
`Array<*>.asLuaTable()` exposes the same storage. Native writes must preserve
the array's element contract, metatable and length.

Re-adopting a Kotlin array preserves its length. A conflicting size, foreign
metatable, existing `size` field or invalid packed length prevents adoption.
Frozen Luau tables cannot be adopted. These helpers apply to generic arrays.

### Array range checks (1C.38)

Following the opt-in policy of KL-048, all supported array subscripts are
unchecked by default. Do not rely on the result of an invalid unchecked
access. Enable `-Xlua-enable-array-range-checks` when generating the final
script, or add it to the compilation’s `compilerOptions.freeCompilerArgs`.
The setting applies to linked code on both dialects and is absent from
the KLIB ABI. An unproven access then checks `0 <= i && i < n` and throws
`IndexOutOfBoundsException` from the runtime KLIB on failure. A write
evaluates the receiver, index and value before checking.

Explicit `index in array.indices`, `getOrNull` and `getOrElse` use the
logical length in either mode. A null element at a valid index does not
trigger the fallback. The standard library KLIB uses the common `Elements`
templates for all supported array types. Collection operations retain their own
contract checks independently of this flag.

### Signed Long values (1C.51–57)

Include the Lua runtime KLIB in `-libraries` when linking Long operations.
The compiler splits literals into signed high and low Int words before
emission. Integer operations preserve all 64 bits. Division uses 64
iterations and honors `-Xinteger-division-check` at the link site.
Conversion to scalar Float or Double combines the signed high word with
an unsigned low word in binary64. The reverse conversion truncates toward
zero, clamps overflow to the signed limits and maps NaN to zero.

For decimal text, `Long.toString()`, typed Long interpolation and direct
`println` use integer arithmetic throughout. The no-radix overloads of
`String.toLong()` and `String.toLongOrNull()` accept an optional ASCII sign
and one or more ASCII decimal digits. Invalid or overflowing input throws
`NumberFormatException` or returns null, respectively. The radix overloads
for parsing and formatting signed integers accept bases 2 through 36.

### Unsigned Long values (1C.60)

Typed `ULong` operations use the same two Int words as `Long` (KL-022).
Unsigned comparisons order both words as unsigned, right shift fills
with zeros and division operates directly on the words. The signed
implementation calls the same division routine with absolute magnitudes.
Both honor `-Xinteger-division-check`. Decimal formatting preserves all
64 bits. Floating conversions use scalar binary64 precision.

Following Kotlin/JS, `LuaUnsignedBoxingLowering` uses the common
`AbstractValueUsageTransformer` to identify erased uses. The internal
`KULong` box distinguishes unsigned values from signed ones in generic
calls, type checks and equality. Native Lua `==` compares boxed values by
unsigned value and distinguishes signed boxes with identical bits. The
box layout is private to the runtime.

### Unsigned words and arrays (1C.61)

`UByte`, `UShort` and `UInt` share signed storage with their respective
counterparts. Unsigned operations recover the magnitude before widening,
division or comparison. Erased values carry distinct unsigned classifiers.

All four unsigned classifiers box through `Any`, erased generics and
`dynamic`, including arguments, table keys and writes. Null stays nil.
An existing box retains its identity. Use an explicit conversion such
as `UInt.MAX_VALUE.toDouble()` when native code expects a magnitude.
Checked casts to unsigned types accept only the corresponding box.

All four unsigned array types use the existing Kotlin array storage,
logical length and optional bounds checks. Each has a distinct metatable.
Elements stay unboxed in storage.

### Unsigned progressions and parsing (1C.62)

Unsigned range expressions construct the standard library's `UIntRange` or
`ULongRange`. UByte and UShort bounds widen to UInt. Stored ranges keep
their unsigned endpoints and can be passed to other library functions.
Iteration uses the standard progression iterators, including for `until`,
`downTo`, `step` and `reversed()`. The iterators test the last element
before advancing, including at `ULong.MAX_VALUE`.

The four unsigned string conversions and their `OrNull` variants accept
ASCII digits and letters with an optional leading `+`. The default radix
is 10. An explicit radix outside 2..36 throws `IllegalArgumentException`.
Check the destination width before multiplication and addition so malformed
or overflowing input throws `NumberFormatException` or returns null.

### Signed integer arrays (1C.36, 1C.46, 1C.55)

`ByteArray`, `ShortArray`, `IntArray` and `LongArray` each use a distinct metatable
and the same logical length, range check policy and storage offset as a
generic array. Size-only primitive array constructors use Luau's
`table.create(size, zero)` or a numeric loop on PUC Lua. LongArray shares
one immutable zero value across those slots. Initializer lambdas write
each element directly in index order. Generic arrays retain sparse storage. Signed integer varargs, spreads and the corresponding
array factories use the same storage. Runtime checks compare metatable
identity. Boolean and Char arrays also have distinct metatables.

### Floating-point arrays (1C.50)

Following Kotlin/JS and KL-022, scalar Float and Double values use
binary64. DoubleArray and generic arrays retain that precision. FloatArray
rounds to binary32 at each storage boundary, including construction,
indexed writes and Float varargs. A typed spread copies already rounded
values. A dynamic spread rounds each native result after capturing its
arity. Each primitive array kind has its own metatable.

Lua 5.3 uses `string.pack` and `string.unpack` with format `f`. Lua 5.1
and Luau use the same arithmetic helper on binary64 VMs with
round-to-nearest, ties-to-even. It computes the binary32 spacing at the
value's exponent, with a minimum spacing of 2^-149, and rounds the
scaled magnitude before restoring the sign. This covers subnormals and
signed underflow. The standard library implements `toBits()`, `toRawBits()`
and `fromBits()` in `libraries/stdlib/lua/runtime/FloatingPointBits.kt`.

### Array traversal (1C.17)

Direct generic array loops capture their receiver once. Numeric traversal
visits slots 1 through `n`, including holes. On Luau, a fresh `arrayOf`
of non-null constants can use `ipairs`, either directly or through an
immutable local whose only read is the loop source. The compiler checks
the stored values because a non-null Kotlin type alone cannot prove
density. Spreads, aliases and unknown values retain numeric traversal.

A direct loop destructuring `withIndex()` binds the Kotlin index as the
slot minus one without allocating an iterator or an `IndexedValue`.
When stored or passed to another function, `withIndex()` returns a lazy
`Iterable` that supplies indexed values on demand.

Array `indices` feeds zero-based bounds into the existing Int progression
path, including `step` and `reversed()`. When checking is enabled, reuse
the proven index for that same array inside the loop. This also works
for destructured `withIndex()`, nonnegative constant starts with `until`
or `..<` and an exclusive array size, and the true branch of
`i in a.indices`. A different array, a changed index or a fresh mutable
read keeps its check. The matcher follows common ForLoopsLowering while
retaining numeric loop headers for emission.

### Varargs and explicit spread (1C.18)

A Kotlin vararg backed by a generic array occupies one parameter. As in
K/JS VarargLowering, omitted varargs get an empty array. Each spread of an
existing array copies its full logical domain at the point of evaluation.
This includes holes and preserves isolation from later writes. Signed integer
varargs use the corresponding primitive array.

KL-016 distinguishes an ordinary dynamic argument (one value), a spread
of an open dynamic result (every result) and a spread of a stored dynamic
value (one value). Mixed arguments use an explicit count. A Kotlin call
receives the finished KArray. A dynamic call unpacks the counted buffer.

### Native values and external bindings (1C.99–104)

`kotlin.lua.LuaTable` and `LuaThread` test the native Lua type. A table
view preserves identity and metatable behavior, including for Kotlin
objects and arrays. Indexing this view passes the key through unchanged.
For example, `array[0]` and `(array as Any as LuaTable)[1]` read the same
element. A native table alone does not satisfy a Kotlin array type check.
`LuaNumber` is a type alias for `Double`.

The `kotlin-stdlib-luau.klib` standard library supplies `kotlin.lua.LuauVector`
and `kotlin.lua.LuauBuffer`. Supply it with `-libraries` or in the Luau
compilation's dependencies. The compiler matches resolved
class IDs, so absent declarations need no stubs. Like `LuaFunction` (function),
`LuaTable` (table) and `LuaThread` (thread), these classifiers test the native
`type` tag (vector or buffer). A cast preserves the original value, including
buffer aliasing. No class table or module export is generated for these types.
The libraries own operations on the values and their availability.

Lua KLIBs declare optional native type tags in `lua_required_native_types`
when their IR defines or uses those classifiers, including private bodies.
The loader validates each supplied KLIB against the selected dialect. Lua
5.1 rejects vector and buffer requirements. Supplying an unused optional
library during compilation does not mark a portable library as Luau-only.
The marker does not replace dependency resolution or declare a runtime ABI.

Top-level external functions, properties and objects use their declared
name in the script environment obtained with `getfenv(1)`. An external
interface describes operations on an existing value. Its companion binds
to the interface's global name. Casts to these interfaces cannot verify
their shape. FIR rejects runtime type tests, class literals and reified
uses that require such a check.

```kotlin
import kotlin.lua.*

external object math {
    @LuaStatic fun abs(value: Int): Int
}

external fun tonumber(text: LuaString, base: Int = definedExternally): Int?
```

Ordinary external methods receive the table as their first argument.
`@LuaStatic` omits that receiver, including through bound references.
Properties access slots directly, single-key indexers use native indexing,
and an operator `invoke` calls the receiver itself. Typed calls keep one
result. Dynamic calls can forward multiple results in open contexts.

`definedExternally` marks an optional external parameter. Omitted trailing
arguments disappear, explicit null passes nil, and gaps before supplied
arguments occupy nil slots. Only a final vararg is supported. An empty
spread does not force omitted parameters into the argument list.

### Native arithmetic imports (1C.136–139)

```kotlin
external interface Vector {
    operator fun plus(other: Vector): Vector
    operator fun times(scale: Double): Vector
}

fun shift(v: Vector, delta: Vector) = v.plus(delta) * 2.0
```

The resolved external member determines the Lua operation. Both `v + delta`
and `v.plus(delta)` use native addition. Multiple signatures can describe
the same operator. A plain `fun plus` still calls a method. Kotlin evaluates
both operands once in source order, even when the result is discarded.
Bound references capture the receiver once.

Supported arithmetic imports are `+`, `-`, `*`, `/`, `%` and unary minus.
The VM applies native semantics, including modulo for negative numbers.
A Kotlin-defined operator still runs its Kotlin body. An external companion
`operator fun invoke` calls the bound value directly, with no implied
`new` or extra receiver. Native ordering alone cannot supply a three-way
Kotlin `compareTo`.

The KMP fixture links a producer KLIB into both dialects and executes the
bindings above alongside structural method calls and native indexing.

### Native module imports (1C.140–144)

```kotlin
@file:kotlin.lua.LuaModule("./pricing")
@file:kotlin.lua.LuaQualifier("rates")
package reservations

@kotlin.lua.LuaName("per-seat") external fun price(seats: Int): Int
```

Both targets emit `require("./pricing")`. The call `price(4)` selects
`rates["per-seat"]` on the returned module and passes one argument.
The Kotlin package adds no lookup. A qualifier traverses dot-separated
fields. A `@LuaName` key is literal, even when it contains dots.

A file-level module supplies the namespace for external declarations.
A declaration-level module binds the returned value directly to an
external function, object, read-only property or interface companion.
A declaration qualifier takes precedence over a file qualifier. Without
a module, lookup starts in the global environment.

```kotlin
@kotlin.lua.LuaModule("./pricing")
@kotlin.lua.LuaQualifier("Voucher")
external interface Voucher {
    val amount: Int
    companion object { operator fun invoke(amount: Int): Voucher }
}
```

`Voucher` and `Voucher.Companion` select the same native value. Calling
`Voucher(12)` invokes that value. A type reference alone emits no import.
The linked setup loads each distinct module ID used by emitted code once.
The loader owns initialization and caching across programs. Kotlin file
and singleton initialization guards remain separate.

Module IDs survive KLIB linkage unchanged. Both dialects pass the exact
string to `require`, including relative paths, dots and extensions. Supply
a loadable ID or configure remapping in a bundler or packager. The compiler
and Gradle plugin provide no module mapping options. External classes
remain unsupported.

### Coroutines (KL-025)

All three dialects use a final continuation argument for suspend calls.
Linking preserves the original suspend declarations in KLIBs. Lowering
uses the common Kotlin inliner and callable-reference adapters. Lua
resolves the intrinsic replacements to their linked stdlib bodies.
A direct return, an exception and the suspension marker are distinct.
The marker is compared by identity, so neither null nor Unit suspends.

A simple tail call can forward its caller's continuation. Otherwise
`LuaCoroutineStateMachine` splits Lua blocks at suspend-call temporaries.
This happens after argument evaluation and loop selection so that a
resume point can reuse the evaluated receiver, arguments and loop state.
Locals used across states become upvalues. A protected segment saves
its exception handler and can return the suspension marker through
`pcall`. Resumption delivers a failure at the original suspension point.
Suspension alone never runs a pending finalizer.

The stdlib supplies the continuation trampoline, interceptor cache and
common coroutine interfaces. It shares Kotlin/JS's single-threaded
`SafeContinuation`. Kotlin suspension does not create a native thread
or call `coroutine.yield`. Dispatchers, scheduling and cancellation
belong to libraries.

The supported entry point is an ordinary Kotlin function starting a
suspend block. Export bridges for suspend functions remain outside this subset. Suspension does not
guarantee preservation of multiple native results.
Pass an explicit container when the number of values matters.

Inside Kotlin code, a raw Lua error retains its failure status and
payload across suspension, even for `error(nil)`. At the boundary to a
user-supplied completion, follow Kotlin/JS `CoroutineImpl.resumeWith`.
Its nullable exception slot treats a native null throw as successful
null completion. Kotlin/Lua likewise delivers an escaping `error(nil)`
as `Result.success(null)` at this boundary only. Other native errors,
including `false`, arrive as failures with the original payload. This
does not change a direct throw from `startCoroutineUninterceptedOrReturn` or
the handling of Kotlin throwables.

### Function values and invocation (1C.20)

Non-suspending lambdas reuse the ordinary function body translator.
Emit native Lua functions directly. Invocation evaluates the receiver
before its arguments and preserves dynamic result lists (KL-016).

Typed calls check the signature at compile time. At runtime, `Function<*>`
and numbered ordinary and suspend function checks accept native functions
and values with a function-valued `__call` on their exposed metatable
(KL-014). Use raw lookup without invoking the value or consulting `__index`.
A successful cast preserves the value and guarantees neither arity nor
support for the continuation protocol. Reflective function checks still
distinguish callable references from lambdas.

A class can implement one effective ordinary or suspending function signature.
FIR counts distinct signatures after substitution, rejecting direct marker
inheritance and conflicting signatures. Only an override of the functional
interface's `invoke` supplies the instance `__call` hook. Suspend implementations
receive the continuation after the declared arguments. Share its body with the
exposed class table for membership checks. Other `operator fun invoke` overloads retain normal Kotlin dispatch.

Use `kotlin.lua.LuaFunction` from the runtime KLIB for native-only callbacks
(1C.98). This intrinsic subtype of `Function<dynamic>` accepts only a native
Lua function. User declarations cannot implement it. A cast tests the
existing representation without adapting a callable table. Pass a forwarding
lambda explicitly when needed and retain it if callback identity matters.

`LuaFunction.invoke(vararg args: dynamic)` uses the dynamic call emitter.
Ordinary arguments occupy one position. Explicit spreads preserve open
results and counted array lengths. Results follow KL-016, including zero
results, trailing nils and adjustment to one result when stored.

Function references use the invoke adapter from `UpgradeCallableReferences`
(1C.35). Capture bound receivers at reference creation. Unbound receivers
are supplied at invocation. The adapter retains virtual calls and evaluates
omitted defaults on invocation. This covers calls through references to
functions, methods, extensions and constructors. Suspend references use
the same adapter and forward the continuation. General reflection remains
outstanding.

Reference equality (1C.97) interns the linked declaration, adaptation flags,
arity and bound count as one identity per link. Compare bound values in
order using Kotlin equality, retaining nulls. Hash the same identity and
values with the Lua runtime KLIB. Reference tables share the class
`__eq` dispatcher. Lambdas and `===` retain identity semantics.

Callable names (1C.94) come from the IR reflection target, including
the original name retained during local declaration lifting. Follow
Kotlin/JS for constructors (`<init>`). Materialized function and property
references are tables with a shared `__call` bridge to the IR adapter.
Widening preserves the same table. Plain lambdas have no reflection target.

### Callable property references (1C.91)

Use the getter adapter from `UpgradeCallableReferences` as a native Lua
function. Both `get` and function invocation execute the adapter, preserving
virtual and custom accessors. Capture bound receivers once and pass unbound
receivers at the call site. Constructing a reference does not run the getter
or initialize its Kotlin file. The reference holds its Kotlin name and
adapters. This layout is internal.

Mutable references (1C.92) retain the setter adapter when supplied by IR.
The getter and setter close over the same evaluated receiver. Unbound
setters receive the receiver before the new value. Both paths call the
resolved Kotlin accessors, including delegated properties.

Callable type checks (1C.95) use that metadata to distinguish function
references, property references and ordinary functions after erasure.
Property checks use the number of unbound receivers and the presence of
a visible setter. Member and top-level delegate tokens support `KCallable`
and `KProperty` metadata only. Ordinary function checks continue to ignore
input arity.

### Lexical captures (1C.21)

As in Kotlin/JS, lift a non-suspending lambda with no captures to a
single function per expression. Keep lambdas that read or write an outer
binding inside their lexical scope, including captures used only by nested
functions. Callable references retain their own adapters and metadata.

Resolve captured values by IR symbol in enclosing function bodies. Nested
functions share a name allocator, so parameters and temporaries cannot
shadow a captured local. Lua upvalues preserve writes across sibling
closures and isolate separate invocations. Loop captures use the existing
iteration bindings. Each nested function owns its returns and jumps.
A bound `receiver::invoke` evaluates the receiver once and captures it
in the reference adapter. The adapter preserves virtual dispatch. In
contrast, `{ receiver(it) }` reads the captured variable on every call.

### Array initializers (1C.22, 1C.26)

For `Array(size, init)`, evaluate size and the initializer expression once,
then use the same negative-size check as `arrayOfNulls`. Fill a fresh table
with a numeric loop, passing `slot - 1` to the initializer and storing one
result at `slot`. A zero length skips every invocation. The explicit size
preserves nil results at all positions.

As in common `ArrayConstructorLowering`, use `asInlinable` and `inline`
to move a direct lambda into the loop. Evaluate a stored callback or
bound receiver before allocation, including on the negative-size path.
Only the compiler-generated initialization loop writes directly to a
fresh array at its proven in-bounds slot. Bind the Kotlin index inside
the loop so closures capture distinct values.

### Inline calls (1C.24)

Run the common inline cycle checker, callable reference upgrade and
`FunctionInlining` after linking. Apply each phase across all modules
before starting the next. This keeps dependency bodies available to the
caller and lets inline lambdas use the caller's locals and return target.

Like the common `ReturnableBlockTransformer`, lower a final block return
to its value. An earlier local return uses a single-pass loop and a break,
with a result variable only for value-producing blocks. Lua uses
`LoweringContext` and needs no result slot for `Unit`. A Kotlin return that exits
an enclosing function stays a return. In expression positions, emit exits
at their evaluation point inside a Lua block. Only branches that complete
normally supply the expression result. Metadata alone supplies no executable
inline bodies.

The common inliner substitutes reified type operands before code generation
(1C.33). Use ordinary classifier checks for linked types and native Lua type
categories for Boolean, String, Int and functions. Int checks use the number
category under KL-022/032, with no attempt to recover a boxed numeric type.
Nullable targets admit nil. Unchecked casts to a non-reified type
parameter evaluate the argument once and check its upper bounds, as in
Kotlin/JS. Nested type arguments remain erased.

Class literals such as `Parent::class` and inlined `T::class` resolve lazily
to one `KClass` per classifier in the linked program (KL-041). The class
reference is separate from the native descriptor. Its `isInstance` method
rejects null and reuses ordinary type checks. Classifiers remain distinct
even when their numeric predicates overlap. The runtime retains simple
names. As in Kotlin/JS, FIR diagnoses direct platform access to
`KClass.qualifiedName`. Calls from common code return null. Numbered
callable references use their effective source signature for class tokens,
excluding bound receivers and the continuation. For a receiver statically
typed as a class in the emitted Kotlin hierarchy, `value::class` evaluates
the receiver once and looks up its concrete class in the same cache.

After inlining, `LuaTypeOfLowering` builds a `KType` for `typeOf<T>()`.
A class classifier is the same `KClass` as its literal. Type arguments retain
nullability, variance and star projections, even though ordinary runtime
casts erase them. A dynamic argument has no classifier. Non-reified
parameters in nested arguments carry their upper bounds. Rendering uses
simple names. Reflecting recursive bounds and callable return types is
unsupported. Generic declarations with recursive bounds remain legal.

### Default arguments (1C.29)

Use the IR argument slots left by FIR and common inlining. An absent slot
requests a default or an empty vararg. An explicit Kotlin null is a supplied
argument. Evaluate the receiver and supplied arguments first, then compute
defaults in parameter order before virtual dispatch (KL-036).

Inline scalar literals, including null, at the call site. Emit a script-local
function on demand for other defaults, including String and Long literals.
Pass the original receiver and preceding arguments to the provider from the
declaring function, including when calling an override. These functions count
toward the chunk local limit. Fully supplied calls bypass them. This internal
convention does not define exported arities or external argument omission.

### Array aggregates and safe access (1C.25)

Object, primitive and unsigned arrays use the common `Aggregates` templates
for `forEach`, `forEachIndexed` and the predicate overloads of `any`, `all`
and `count`. Their inline bodies use the existing array loop lowering.
The `Elements` templates supply `getOrNull` and `getOrElse` for the same
array families. Both check the logical bounds even when implicit checks
are disabled. An in-bounds null or false value never calls the fallback.

### Array copies and fills (1C.26)

The Lua generator uses the common `ArrayOps` signatures and documentation
for `copyInto`, `copyOf`, `copyOfRange` and `fill`. These operations validate
logical ranges before writing, independently of implicit array checks.
Copies preserve overlapping ranges and holes. The shared move helper uses
one-based inclusive storage keys. The public ranges stay zero-based with
an exclusive end. Lua 5.3 and Luau lower calls to the stdlib move helper
to `table.move`. Lua 5.1 runs its overlap-safe Kotlin loops.

Build the dialect KLIBs from the runtime and generated sources using the
in-tree compiler. From the repository root on Linux or macOS:

```sh
./gradlew :kotlin-stdlib-lua:assemble dist
compiler=dist/kotlinc/bin/kotlinc-lua
metadata=libraries/stdlib/build/classes/kotlin/metadata/commonMain
stdlib=libraries/stdlib/lua/build/libs/kotlin-stdlib-lua.klib
"$compiler" -lua-target 5.1 -libraries "$metadata:$stdlib" -output /tmp/main.lua Main.kt
```

For Lua 5.3 change only `-lua-target` to `5.3`. For Luau use `-lua-target luau`
with `kotlin-stdlib-luau.klib`. The KMP fixture compiles both libraries in
one project. It shares built-ins, runtime and generated sources through
`luaCommonMain` and adds native vector and buffer declarations in `luauMain`.
The standalone build mirrors this layout with the in-tree compiler because
the bootstrap plugin has no Lua targets.

Regenerate the subset after changing the template selection or upstream bodies:

```sh
./gradlew :tools:kotlin-stdlib-gen:jar
dist/kotlinc/bin/kotlinc -classpath libraries/tools/kotlin-stdlib-gen/build/libs/kotlin-stdlib-gen-*.jar \
    -script libraries/stdlib/lua/generateArrays.kts libraries/stdlib/lua/generated/_Arrays.kt libraries/stdlib/lua/common/generated/_Arrays.kt
```

### Shared box tests

`:lua:lua.tests:generateTests` uses the Kotlin JUnit 5 generator for
`compiler/testData/codegen/box` and `boxInline`. Generated suites live in
the build directory. Each dialect has a separate runner. To run one shared
case, select the generated nested class and method from the repository root.

```bash
./gradlew :lua:lua.tests:test -PluaTestTools=/absolute/path/to/tools \
  --tests 'org.jetbrains.kotlin.lua.test.FirLua51BoxTestGenerated$Box$Arrays.testForEachBooleanArray'
```

Use `FirLua51BoxTestGenerated`, `FirLua53BoxTestGenerated` or
`FirLuauBoxTestGenerated` to select one runtime. The tools directory
contains `lua5.1`, `lua5.3` and `luau`. Without the property, the shared
suite runs the commands from PATH. A missing interpreter fails the test.

All three runners use `TargetBackend.LUA` for backend directives. The test
task builds `kotlin-test-lua.klib` and `kotlin-test-luau.klib` in
`libraries/kotlin.test/build/libs` from common assertions and Lua actuals.
The stdlib suites use the same generated registration as standalone programs
and KMP tests. Run all groups on the three VMs with

```bash
./gradlew :lua:lua.tests:test -PluaTestTools=/absolute/path/to/tools \
  --tests '*LuaStdlib*Test' --tests '*LuaTestRegistrationTest'
```

`LuaStdlibTest.allSharedSourcesPresent` checks that every Kotlin file in
`libraries/stdlib/test` belongs to a group. Keep tests together with the
files defining their helpers. Each group checks the number of completed
tests. The collection stress and random tests allow up to 15 minutes per VM.

Prefer shared assertions. The portable Kotlin/JS array classifier test also
runs unchanged. `LuaStdlibCommonTest` filters individual methods where the
shared expectations require binary32 scalar parsing, specific number
spellings, secure UUID generation or subsecond wall-clock resolution.
`libraries/stdlib/lua/test/PlatformContractsTest.kt` checks the corresponding
Lua behavior, including numeric rendering against the executing VM.

The shared compiler test infrastructure splits files and modules, preprocesses
sources and finds the package of `box()`. The Lua facade compiles regular
dependencies to KLIBs and the module containing `box()` to a script with
IR verification. Each platform leaf compiles with its transitive `dependsOn`
sources using the CLI fragment graph. If the fixture declares its own
parameterless `main`, the facade compiles the fixture to a KLIB and links
the generated launcher separately.

The shared suite enables array range checks and integer division checks to
exercise Kotlin exception behavior. The CLI defaults stay unchecked.
The runner executes the script with a ten-second timeout.
The facade includes friend KLIBs in `-libraries` and passes their paths to
`-Xfriend-modules` for FIR visibility checks, as in Kotlin/JS and Kotlin/Wasm.

### Lua-specific tests

Keep Lua-specific execution and emission regressions under
`compiler/tests-integration/testData/lua/box/`. Prefer an existing shared
box case for portable Kotlin semantics. `LuaCompilerInvocationTest.boxTests`
adds a separate `main` to each package-free file. Use a parameterless
`fun box(): String` returning `"OK"`. For numeric cases use a line such
as `// EXPECTED: 7` and return the integer directly.

Tests requiring the Lua runtime use the platform KLIBs built by `:dist`.
The compact String storage test uses `-Xfriend-modules` to inspect internal
fields without adding probe declarations to the standard library.

```bash
./gradlew -PluaTestTools=/absolute/path/to/tools :compiler:tests-integration:test --tests '*LuaCompilerInvocationTest' \
  :kotlin-gradle-plugin:functionalTest --tests '*LuaFrontendTest'
```

Without this property the CLI and Gradle integration tests check compilation
and diagnostics only.

## Module layout

Both dialects share these Gradle projects. The default imports provider,
FIR component, metadata loader, backend, AST and test fixtures are active.
The other projects reserve module boundaries for future work.

`compiler/tests-common` exposes the Lua CLI alongside the JVM and JS CLIs
to integration tests. Generators obtain compiler dialects through the
`lua/lua.tests` fixtures. KGP bundles `lua.config` with its internal compiler
dependencies alongside JS and Wasm. Its public options use the generated
Gradle type.

| Module | Responsibility |
| --- | --- |
| `core/compiler.common.lua` | Supply common imports through `LuaDefaultImportsProvider`. No Lua-specific imports are added yet. |
| `compiler/fir/fir-lua` | Expose the session dialect through `FirSession.luaTarget`. The session factory stays in the shared FIR entrypoint. |
| `compiler/fir/checkers/checkers.lua` | Define and register Lua diagnostics and checkers. |
| `compiler/ir/serialization.lua` | Load common metadata with `loadLuaKlibs`. Serialize Lua KLIBs and link dependency IR. |
| `lua/lua.frontend` | Extend the metadata foundation with shared source compilation. Gate external declarations and interop diagnostics on actual capabilities. |
| `compiler/ir/backend.lua` | Lower actualized IR and verify it. Future dialect-specific transformations follow shared lowering and precede AST construction. |
| `lua/lua.ast` | Represent the emitted syntax. Validate dialect-only constructs and print source with correct precedence and escaping. Keep runtime policy out of the printer. |
| `lua/lua.tests` | Generate and execute shared Kotlin box tests for Lua 5.1, Lua 5.3 and Luau. |

`WebCliPipeline` illustrates phase composition. Its frontend selects JS or
Wasm sessions, its FIR-to-IR path uses JS platform descriptors and its KLIB
writer chooses JS or Wasm manifests. A Lua pipeline should share neutral
helpers only. Audit individual JS and Wasm passes for assumptions about
numbers, equality, object layout and imports before reuse.

## Proposed compatibility boundary

Lua KLIBs currently contain shared metadata and pre-dialect IR.
Late dialect selection is viable only if resolution, signatures, inline bodies,
intrinsics and serialized IR retain equivalent meaning. An inline function can
use a dialect-specific intrinsic even when its public signature mentions
only Kotlin types.

Before accepting dialect-specific libraries, specify manifest requirements,
built-ins identity and `KlibPlatformChecker` rules. Check transitive requirements
before linking. Reject incompatible libraries or produce specialized variants
when a common representation loses information. Prove this with one neutral
library linked for both dialects and tests that reject incompatible dialects.
Include the selected dialect and relevant runtime inputs in final
output cache keys. Revisit frontend caches if those inputs affect analysis.

Prefer common Kotlin standard library sources and shared runtime contracts.
Keep dialect implementations separate where semantics differ.

## External ecosystems

Lua interoperability must remain general-purpose. Bindings for
Roblox, LÖVE, Neovim and other ecosystems are ordinary Kotlin/Lua library
dependencies. Applications are responsible for making external APIs available
at runtime. Independent Gradle plugins can validate dependencies and package
applications for a particular ecosystem.

The compiler, core KGP and KLIB manifests do not identify execution ecosystems.
Future module emission and runtime integration should express concrete
requirements such as the module loading mechanism.

## Native byte strings and Kotlin text (1D.1–6)

`kotlin.lua.LuaString` denotes a native byte string. Its type check tests
`type(value) == "string"`. Casts preserve every byte, including embedded
zeros and malformed UTF-8. A table with a `__tostring` method fails the test.

A statically typed `Char` uses an unsigned 16-bit code unit. `Char(code)`
checks its argument, while `code.toChar()` keeps the low 16 bits. At erased
boundaries such as `Any` and generic array storage, the internal `KChar`
box preserves the distinction between a character and an equal-valued Int.
Nullable values use nil for null. A character converted to text can contain
an isolated surrogate.

### Built-in declarations

`libraries/stdlib/lua/builtins` contains Lua actuals. The shared built-ins
generator writes `Array.kt`, `Arrays.kt`, `Primitives.kt`, `Boolean.kt` and
`Char.kt`. Run `./gradlew :generators:generateBuiltins` after changing the
generators. The generated array classes describe the Kotlin operations
and the effect of `-Xlua-enable-array-range-checks`.

The stdlib build reads two source manifests relative to `libraries/stdlib`.
In `lua/sharedSources.txt`, entries under `src/`, `common/src/` and
`lua/common/` are common sources. Other entries supply platform code.
`lua/additionalCommonSources.txt` adds common sources from other trees,
including unsigned types and regex support. Both dialect KLIBs compile
these sources with `lua/builtins`, `lua/runtime` and `lua/generated` plus
either `lua/puc` or `lua/luau`. The internal `kotlin.io.Serializable`
marker comes from `common/src/kotlin/ioH.kt` and has an empty Wasm
actual. It does not provide serialization.

Lua shares `ArrayDeque` and the abstract mutable collection implementations.
Its `ArrayList`, `HashMap` and `HashSet` adapt the Native/Wasm implementations
to support subclassing and ordinary virtual dispatch (KL-024). List iterators
use indexed access and logical size, including for null elements. The map
uses Kotlin hashes and equality for probing. Its private tables encode null
keys and values with a single identity token and decode them on reads,
including through entries and collection views.

`lua/runtime/arrayIterator.kt` supplies iterators for generic, primitive
and unsigned arrays. The generated collection, sequence and array
extensions live in `lua/generated`.
`LinkedHashMap` and `LinkedHashSet` are type aliases for the corresponding
insertion-ordered hash collections. Their constructors and members are
available through the underlying classes.

On PUC-Lua, console operations use the standard `io` library. Luau buffers
partial lines for its line-oriented `print` function. Since stock Luau has
no standard input function, `readln()` and `readlnOrNull()` throw
`UnsupportedOperationException`.

A library can expose its own line reader backed by a callback or a stream
of decoded text chunks. For event-driven input, a suspending reader can
wait for the next line. This requires a source of input from the embedding
application. It does not change the behavior of `kotlin.io.readln()`.

Both libraries use the common `kotlin.uuid.Uuid` implementation. Parsing,
formatting and conversions work without a random source. Stock PUC-Lua
and Luau lack a portable source of cryptographically secure random bytes.
Consequently, `Uuid.random()`, `generateV4()`, `generateV7()` and
`generateV7NonMonotonicAt()` throw `UnsupportedOperationException`.
The failure occurs in `secureRandomBytes` in `lua/runtime/uuid/UuidLua.kt`.

Like Kotlin/JS, Lua pairs the common `Nothing` declaration with
`jvm/builtins/Nothing.kt`. Both platforms expose an upstream FIR issue
with dynamic comparisons. For example, this fails during FIR-to-IR
conversion on the Kotlin 2.5.0 baseline.

```kotlin
fun main() {
    val max = UInt.MAX_VALUE
    val native: dynamic = max
    if (native != max) return
    println(native < max)
}
```

FIR uses the lower bound of `dynamic` (`Nothing`) to infer an equality
contract. After the equality check, FIR resolves `UInt.compareTo` with
one ordinary argument. FIR-to-IR still expects a dynamic call with a
vararg argument list. The Lua comparison fixture checks ordering before
equality so both operations can be exercised independently.

Bodyless declarations describe operations supplied by the compiler.
`@IntrinsicConstEvaluation` identifies operations eligible for constant
evaluation. The Lua linker preserves the compiler's canonical symbols for
primitive types, arrays and intrinsic functions across KLIB boundaries.
Ordinary implementations such as `String` and `Throwable` link their
Kotlin bodies. A declaration alone does not enable a new lowering.

### String storage and construction (1D.7)

Each dialect KLIB actualizes the common `String`, `CharSequence`, `Comparable`
and `Enum` declarations. See `libraries/stdlib/lua/builtins/String.kt`.
The final Kotlin object owns an immutable Lua byte string and a width
flag. ASCII text uses its bytes unchanged, including embedded zeros. Any
other text stores every UTF-16 code unit as two little-endian bytes without
a BOM. The compiler writes literal code units directly. No character set
encoder handles Kotlin literals in linked programs.

The linker shares equal string constants after constant evaluation, including
folded `trimIndent` and `trimMargin` calls. It emits one binding per live literal
with DCE enabled. Runtime strings retain object identity under `===`, including
through nullable and erased types. There is no runtime intern table.

Length and zero-based indexing take constant time. A supplementary
character occupies two indices. A slice may preserve just one surrogate.
An ASCII-only slice returns to narrow storage. Equality checks both width
and bytes, since the same bytes can represent different strings. Ordering
and hashing use UTF-16 code units. Concatenation widens an ASCII operand
only when necessary. Adjacent surrogates require no special join logic.

The Lua runtime KLIB supplies text operations in
`libraries/stdlib/lua/runtime/text`. Slices, literal search, region
comparisons, replacements and `CharArray` copies all use UTF-16 offsets.
Case-insensitive matching uses Kotlin's generated Native/Wasm simple
case mappings. It compares individual characters without locale rules
or multi-character expansion. String searches treat Lua pattern characters
literally.

`kotlin.text.Regex` uses the Native/Wasm regex engine. For example,
`"[0-9]+".toRegex()` matches a run of digits and reports its range in UTF-16
code units. The Lua regex helpers in `runtime/text/RegexChar.kt` leave
supplementary code points unchanged during case conversion.

Loops over a statically known `String` using the standard iterator capture
the receiver once and read code units directly in a numeric loop.
`CharSequence.indices` captures the logical length once for numeric loops
and membership tests. Access through a custom sequence stays virtual.
Outside direct loops, `CharSequence.indices` returns an `IntRange` and
`CharSequence.iterator()` returns a `CharIterator`.

Kotlin `String.toString()` returns the same object. Interpolation and
erased calls retain the original code units. Lua `__tostring` and
`String.toUtf8()` share the same conversion. ASCII reuses the payload
directly. Wide strings are encoded as UTF-8 on demand, replacing each
isolated surrogate with U+FFFD. `LuaString.decodeUtf8()` rejects malformed
input with `IllegalArgumentException`. Both extensions live in `kotlin.lua`.

Native byte strings arriving through `Any?` satisfy `is LuaString` and
fail `is String` and `is CharSequence`. Use `"42".toUtf8()` with the external
`tonumber` above. Dynamic calls, table keys and external declarations
perform no implicit transcoding. An external signature using `String`
requires a Kotlin object on both sides of the call.

Compile producer KLIBs against the same Lua stdlib as the consumer so
references to `kotlin.String` resolve during linking. Metadata-only
bootstrap scripts still use native strings. The storage layout and
interning strategy remain internal.

## Joint compiler and KMP roadmap

1. **1B.2–1B.3 – frontend and initial lowering.** The CLI and a
   KMP functional fixture share one compiler entry point.
   Both paths produce in-memory IR. Exercise real main/test
   compilation relationships before exposing a public `lua(...)` DSL.
   Do not invoke a local distribution from published tasks.
2. **1B.4b – IR to Lua AST.** The standalone and KMP fixtures compile
   the executable subset through the same pipeline and printer.
3. **1B.5 – internal KMP compilation.** Register per-dialect script tasks
   with shared sources and distinct outputs.
4. **1B.6–1B.7 – internal targets and backend tests.** Use the default
   KMP hierarchy and run data-driven box tests for both dialects.
5. **1C – incremental language support.** Start each change with a failing
   box case, then implement the lowering or emission rule. Run both dialects
   and the KMP fixture before expanding the supported subset. 1C.1 covers
   local values, primitive intrinsics and conditional expressions. 1C.2
   adds pre-test and post-test loops, labeled jumps and integer counters.
   1C.3–1C.5 cover calls, dynamic access and multiple results. 1C.6
   establishes runtime declarations and symbol lookup.
6. **1C.7 – library compilation.** Exercise KLIB writing,
   metadata and dependency IR linking before dynamic iteration (1C.8).
   For each enabled dialect, run a standalone source and a
   KMP project containing `commonMain`, Lua sources and an expect/actual pair.
   Assert the same output with the matching interpreter. Include negative
   tests for incompatible variants. Neither path alone completes this gate.
7. **1C.8 – dynamic iteration.** Exercise native generic-for headers,
   stored iterators, positional results and structured jumps on both dialects.
8. **1C.9 – direct Int ranges.** Check numeric loop bounds, empty ranges,
   side effects, labeled jumps and extreme endpoints across both dialects.
9. **1C.10 – dynamic writes.** Check native keys, evaluation order and
   assignment metamethods, including writes from linked Kotlin code.
10. **1C.11–12 – classes and inheritance.** Exercise initialization, virtual
    dispatch, interface defaults and qualified super calls across KLIBs in
    standalone and multiplatform builds.
11. **1C.13 – nominal type checks.** Check transitive membership, nullable
    targets, smart casts, single evaluation and cross-module identity.
12. **1C.14 – throwable runtime.** Exercise typed catches, rethrow identity
    and throwing casts against linked exception classes.
13. **1C.15 – runtime checks.** Validate assertions, preconditions and
    runtime steps on both dialects.
14. **1C.16 – generic arrays.** Check storage, nullable slots, mutation,
    bounds and native access on each dialect.
15. **1C.17 – array loops.** Check nullable slots, indices, destructured
    withIndex and mutation during traversal.
16. **1C.18 – varargs.** Validate empty packs, snapshot order and the
    distinction between typed spreads and dynamic result expansion.
17. **1C.19 – linked helpers.** Exercise the runtime as a distinct KLIB
    for CLI and KMP. Check mixed spreads with trailing nils across dialects.
18. **1C.20 – function values.** Check invocation, erased arity, native boundaries
    and result forwarding on both dialects.
19. **1C.21 – captures.** Exercise shared mutation, receiver evaluation,
    escaping closures, loop variables and cross-module calls.
20. **1C.22 – array initialization.** Exercise ordered effects, nullable
    elements, stored initializers and callbacks crossing KLIB boundaries.
21. **1C.23 – generic extensions.** Use resolved IR argument order for
    extension receivers, including receiver lambdas. Ordinary function type
    parameters are erased.
22. **1C.24 – inline calls.** Check local and non-local returns and a
    cross-module inline extension.
23. **1C.25 – array aggregates.** Generate the common object array
    algorithms and execute them through separate CLI and KMP libraries.
24. **1C.26 – inline array construction.** Test nested captures, labeled
    returns and jumps to enclosing loops on both dialects.
25. **1C.27 – inline expression exits.** Check conditional returns and loop
    exits in operands, including a linked inline extension.
26. **1C.28 – inline argument copies.** Reuse a Lua local when an immutable
    binding directly reads another immutable binding. Preserve snapshots of
    mutable arguments across lambda calls.
27. **1C.29 – default arguments.** Check evaluation order, recursive defaults,
    explicit nulls and virtual dispatch across a KLIB boundary.
28. **1C.30 – secondary constructors.** Verify delegation with and without
    a primary constructor, base receiver identity and initialization order.
29. **1C.31 – objects and companions.** Exercise lazy initialization, recursive
    access, failure and cross-module companion identity.
30. **1C.32 – generic classes.** Erase ordinary type arguments. Exercise
    substituted method dispatch, linked properties and star projections.
31. **1C.33 – reified type checks.** Verify direct and linked inline predicates
    and safe casts, including nullable and erased targets.
32. **1C.34 – protected exits.** Exercise non-tail returns, dynamic arity
    and labeled jumps through nested cleanup.
33. **1C.35 – function references.** Check bound receiver evaluation,
    virtual dispatch and default argument adaptation.
34. **1C.36 – IntArray.** Verify zero fill, constructor lambdas, runtime
    identity, checked access, traversal and spread.
35. **1C.37 – Int multiplication.** Verify low bits, overflow and single
    evaluation of operands, including in a KMP array initializer.
36. **1C.38 – opt-in array checks.** Compare checked and unchecked indexing,
    explicit lookup contracts and safe check elimination.
37. **1C.39 – signed Int division.** Verify truncation, remainder signs,
    overflow and operand evaluation order on both dialects.
38. **1C.40 – checked Int division.** As on Kotlin/JS, pass
    `-Xinteger-division-check` at final code generation (KGP
    `freeCompilerArgs`) to throw `ArithmeticException` on zero divisors
    for `/` and `%`. Checks are off by default. Unchecked division by
    zero has no portable result.
39. **1C.41 – Int bit operations.** Mask shift counts to five bits, use
    Luau `bit32` or portable Lua 5.1 arithmetic, and return signed results.
40. **1C.42 – constant operands.** Skip zero checks for known nonzero
    divisors. Multiply directly when one constant has magnitude below
    2^22. Compare both dialects with Kotlin/JVM at signed boundaries.
41. **1C.43 – Byte and Short values.** Share the Lua number representation
    with Int, including nullable values and erased type checks (KL-022).
42. **1C.44 – signed integer conversions.** Preserve widening and identity
    conversions. Narrow to the signed low 8 or 16 bits only where required.
43. **1C.45 – mixed signed arithmetic.** Promote arithmetic to Int, preserve
    the result width of increments and decrements, and compare without overflow.
44. **1C.46 – ByteArray and ShortArray.** Verify runtime identity, indexing,
    iteration, spread copies and explicit lookup contracts on both dialects.
45. **1C.47 – Double arithmetic.** Use binary64 literals, native arithmetic
    and `math.fmod`. Typed equality follows IEEE rules. Explicit `compareTo`
    orders negative zero before positive zero and NaN after all numbers.
46. **1C.48 – scalar Float.** Like Kotlin/JS, emit the decimal form of
    Float literals and compute using binary64. Resolve `isNaN`, `isFinite`
    and `isInfinite` on Float and Double by their Kotlin symbols.
47. **1C.49 – Float and Double to Int.** Truncate toward zero, map NaN
    to zero and saturate out-of-range values at the signed limits.
    Convert through Int for subsequent Byte and Short narrowing.
48. **1C.50 – floating arrays.** Round FloatArray writes to binary32.
    Verify halfway cases, subnormals, overflow, signed zero, varargs and
    DoubleArray precision in the CLI and KMP.
49. **1C.51 – exact Long values.** Split literals before Lua emission and
    compare signed high words followed by unsigned low words. Supply the
    Lua runtime KLIB with `-libraries`. Kotlin signatures retain `Long`,
    including across KLIB boundaries. The internal KLong layout remains
    private to the runtime and compiler (KL-022).
50. **1C.52 – Long arithmetic.** Sign-extend smaller integers, retain low
    bits when narrowing and propagate carry and borrow between words.
51. **1C.53 – Long bit operations.** Use the low six shift-count bits
    and transfer bits between words using existing Int operations.
52. **1C.54 – Long products and division.** Use 16-bit partial products
    and exact binary division. The existing `-Xinteger-division-check`
    applies to both Long division and remainder at final linking.
53. **1C.55 – Long conversions and arrays.** Saturate floating conversions
    and preserve signed words in LongArray storage, copies and KMP calls.
54. **1C.56 – decimal Long formatting.** Format exact signed words for
    `Long.toString()`, typed Long templates and `println` in the runtime KLIB.
55. **1C.57 – decimal Long parsing.** Accumulate negative values with
    overflow checks. Resolve nested metadata declarations for companion
    constants referenced by runtime and application KLIBs.
56. **1C.58 – erased Long equality and hashing.** Compare both words through
    `Any` and generic parameters. Mix the high and low halves with XOR.
    Native Lua equality dispatches to the same erased comparison for KLong.
    Other supported references retain identity with weakly held hash keys.
57. **1C.59 – Long progression loops.** Traverse direct and stored Long ranges
    and progressions with exact two-word state. Align each step before
    reversal or another step. Check the final element before advancing.
58. **1C.60 – ULong arithmetic.** Share signed storage and lower unsigned
    operations, conversions and boxing for erased calls.
59. **1C.61 – Unsigned words and arrays.** Lower smaller unsigned values
    and specialize arrays for all four unsigned widths.
60. **1C.62 – Unsigned progressions and parsing.** Use unsigned range
    classes and parse unsigned integers in bases 2 through 36.
61. **1C.63–67 – Dynamic operators.** Compare by receiver semantics,
    emit native arithmetic, short-circuit with Lua truthiness, adapt
    implicit inputs and preserve evaluation order in compound updates.
62. **1C.68–72 – Object methods and data classes.** Dispatch equality,
    hashing and text conversion through Kotlin overrides. Reuse generated
    members for data classes, including copies and destructuring across KLIBs.
63. **1C.73–77 – Special class kinds.** Consume data objects, sealed
    hierarchies and enum classes from a shared Lua KLIB. Verify exhaustive
    dispatch, singleton identity and entry overrides on both dialects.
64. **1C.78–82 – Captures and member delegates.** Instantiate inner classes,
    consume anonymous implementations with mutable captures and read
    delegated properties from one producer KLIB on both dialects.
65. **1C.83–86 – Property access.** Verify checked lateinit reads, local
    delegates and string addition in a closure returned by a KLIB producer.
66. **1C.87–90 – File properties.** Initialize linked files lazily and verify
    top-level delegation and first-write behavior on both dialects.
67. **1C.91–93 – Callable property references.** Consume bound, unbound and
    top-level references across KLIBs with the same accessor behavior on both dialects.
68. **1C.94–96 – Callable metadata.** Preserve Kotlin names and distinguish
    erased callable kinds across a KLIB producer and both target consumers.
    Verify a consumer override of a producer's function implementation.
69. **1C.97 – Callable equality.** Compare and hash callable references
    across Kotlin/Lua libraries, including bound properties and methods.
70. **1C.98 – Native functions.** Check strict casts and native invocation,
    including argument spreads and result counts on both dialects.
71. **1C.99–100 – Native types and indexing.** Check native values and
    preserve table keys, evaluation order and nil deletion.
72. **1C.101–103 – External bindings.** Bind globals, structural members,
    static functions and optional parameters on both dialects.
73. **1C.104 – Linked bindings.** Exercise external declarations and
    native table access across a KMP producer and its consumers.
74. **1C.110 – Output granularity.** Reuse Kotlin/JS artifact grouping and
    execute whole-program, per-module and per-file output on both dialects.
75. **1C.111–116 – Named library exports.** Resolve the root API before
    packaging and consume linked CLI and KMP libraries from both Lua VMs.
76. **1C.117–120 – Export selection and arity.** Verify file-wide selection,
    exclusions, direct functions and shortened calls through CLI and KMP.
77. **1C.121–126 – Class and singleton exports.** Exercise named and direct
    identities, constructors, method aliases and property contracts through KMP and CLI.
78. **1C.127–130 – Companion exports.** Verify static functions, property
    accessors and first-access publication through CLI and KMP.
79. **1C.131–135 – Factories, operators and enums.** Check named secondary
    constructors, arithmetic, ordering and lazy entry identity through CLI and KMP.
80. **1C.136–139 – Native arithmetic imports.** Verify overload selection,
    callable references and native operators across KLIB boundaries.
81. **1C.140–144 – Native modules.** Verify literal names, exact loader
    arguments, qualified fields and companion bindings across KLIBs.
82. **Library and publication coverage.** Round-trip a local Maven publication
    with Gradle module metadata and verify transitive selection, incremental
    invalidation, compiler version compatibility and dialect matching.

Both target kinds share `KotlinPlatformType.lua`. Reusing a name with the
same preset configures the existing target.
The preset determines the UKLIB platform attribute even for renamed targets.

## Open decisions

No ABI is frozen. Numeric and string semantics, object layout, generics,
coroutines, loader cycles, runtime interop, external naming, standard
library packaging and binary compatibility all require experiments.
