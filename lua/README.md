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
of platform identity. The spellings `luau` and `5.1` identify Luau and PUC-Lua
5.1 respectively. Neither implies a superset of the other. Never compare enum
ordinals to infer capabilities.

`CompilerConfiguration.luaTarget` is unset until selected. There is no
default dialect or supported Lua KLIB yet. Additional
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
  There is no Lua preset, public DSL entry point or automatic stdlib dependency.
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
  alongside the platform attribute. Consumers request the generated Gradle
  `LuaTarget.target` spelling. An exact match takes precedence over an explicit
  `portable` producer. A dialect-specific producer must match the consumer.
  These rules select **declared** variants. They do not prove KLIB safety.

Run the focused regression tests with
`./gradlew :compiler:tests-integration:test --tests '*CliTestGenerated*Metadata*'`
and `./gradlew :kotlin-gradle-plugin:test --tests '*LuaAttributesTest'`.

Gradle can match a producer missing a requested attribute. Before enabling
publication, require explicit attributes on every Lua variant and validate
the selected manifest and transitive requirements. Reject unverified or
ambiguous variants. Never infer portability from a missing attribute.
Use a common metadata variant for shared sources. Publish platform variants
only when a compatible runtime and linker exist.

## Compiler invocation (1B.1–1B.4b)

Build with `./gradlew dist`. Run `dist/kotlinc/bin/kotlinc-lua` (or
`kotlinc-lua.bat` on Windows) with `-help` or `-version` without a dialect.
Choose `-lua-target luau` or `-lua-target 5.1` explicitly. Pass the common
standard library metadata with `-libraries`. Separate multiple paths with
the system path separator. The frontend currently requires the default
light tree parser. Save this example as `Seating.kt` in a scratch directory.

```kotlin
fun seatsLeft(capacity: Int, reserved: Int): Int = capacity - reserved
fun main() { println(seatsLeft(12, 5)) }
```

From the repository root on Linux or macOS, substitute the source path
in the following command.

```bash
./gradlew :kotlin-stdlib:compileCommonMainKotlinMetadata dist
stdlib=libraries/stdlib/build/classes/kotlin/metadata/commonMain
dist/kotlinc/bin/kotlinc-lua -lua-target 5.1 -libraries "$stdlib" -output /tmp/seating.lua /path/to/Seating.kt
lua5.1 /tmp/seating.lua
dist/kotlinc/bin/kotlinc-lua -lua-target luau -libraries "$stdlib" -output /tmp/seating.luau /path/to/Seating.kt
luau /tmp/seating.luau
```

Each script prints `7`. Supply an explicit `-output` ending in `.lua` or
`.luau`. Only `-lua-target` selects the dialect. Frontend errors and
unsupported constructs leave any existing output untouched. The launcher
rejects `-Xdump-perf` before the common pipeline can write a report.

`:compiler:cli-lua` provides `K2LuaCompiler`. Its `LuaCliPipeline` runs
five phases for script compilation.

1. `LuaConfigurationPipelinePhase` sets the platform, translates the dialect
   through `LuaTarget.fromString` and registers libraries and source roots.
2. `LuaFrontendPipelinePhase` collects files, loads common metadata and runs
   FIR resolution and checkers.
3. `LuaFir2IrPipelinePhase` converts checked FIR to in-memory IR and
   binds common calls to their actual declarations.
4. `LuaIrLoweringPipelinePhase` runs shared backend lowerings in place
   and validates the resulting module when IR verification is enabled.
5. `LuaCodegenPipelinePhase` translates the module to the Lua AST, prints
   the script and replaces the destination after writing a temporary file.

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

The internal `KotlinLuaCompilerArgumentsProducer` translates one joint
compilation into `K2LuaCompilerArguments`. It uses the generated options
helper for dialect selection and KGP's `K2MultiplatformStructure` for
fragment names, refinement edges and source membership. Tooling can request
primitive options without resolving files. The dependency contribution
passes common metadata paths via `-libraries`. The source contribution
adds source paths and their fragment assignments.

`KotlinLuaCompilerArgumentsProducerTest` round-trips named main and test
inputs through the CLI parser. `LuaCompilerInvocationTest` exercises
the corresponding fragment flags through FIR for both dialects, including
an incompatible actual return type.

### Internal KMP script compilation

`registerLuaCompilation` registers a `Kotlin2LuaCompile` task for a named
leaf source set, dialect and library collection. It walks the transitive
`dependsOn` graph lazily and maps source sets and edges to K2 fragments.
Task filters apply to both source arguments and fragment membership.
For example, `compileKotlinGame` writes `build/lua/game/main.lua`.
Gradle tracks inputs and outputs for up-to-date checks. Build caching
stays disabled until output relocatability is verified.

`LuaFrontendTest` registers tasks for `gameMain` and `legacyMain` sharing
`luaMain` and `commonMain`. It supplies common stdlib metadata from
`:kotlin-stdlib`, checks the embeddable compiler version against KGP and
invokes each task action. It checks an incompatible actual before compiling
the valid sources and running each script when interpreter paths are supplied.

Run `./gradlew :kotlin-gradle-plugin:functionalTest --tests '*LuaFrontendTest'`.
Registration is internal. Until Lua has a Kotlin target and compilation model,
KMP can report manually connected source sets as unused and warn about the
default hierarchy template. Separate compilation and test-to-main friend
dependencies remain open.

### Compiler resolution and Build Tools API

`KotlinPluginWrapper` supplies the version-matched compiler classpath to
`AbstractKotlinCompileTool`. The Lua task serializes arguments with
`toArgumentStrings` and forks `K2LuaCompiler` on that classpath.
The Build Tools API
runner resolves its own implementation classpath and needs a platform
operation factory, a toolchain operation and a result contract. Its API and
implementation generators explicitly select supported argument levels.
Lua has no compilation operation to consume a new level yet. Add it to both
generators with that operation and test version compatibility before enabling
that runner. The existing metadata operation continues to accept the Lua family.
Neither path should depend on a local compiler installation.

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

Common metadata supplies declarations for analysis only. The frontend
rejects libraries with platform IR or a non-common platform marker.
These tests establish neither runtime arithmetic behavior nor Lua KLIB
compatibility. A platform standard library and automatic dependency
resolution remain future work.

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

`LuaBackendContext` carries the compiler configuration, IR built-ins and
diagnostic reporter for one compilation. The full `CommonBackendContext`
requires backend symbols and runtime support for features such as shared
variables and inner classes. Introduce those services as their implementations
become available.

Both dialects run Kotlin's `StripTypeAliasDeclarationsLowering` on the
actualized module. Type aliases have no executable declaration. The seating
test checks that `SeatCount` disappears while the parameter and result
remain `Int` and the call still targets the actual function. The post-pass
validator honors `-Xverify-ir` and the common checker selection flags.

This is the executable path. Future library compilation must preserve
aliases in Kotlin metadata before any destructive lowering. The phase
does not choose numeric semantics or emit Lua.

## Lua syntax and printing (1B.4a)

`:lua:lua.ast` represents a small subset of native Lua syntax independently
of Kotlin IR. `LuaPrinter` prints a block or expression for an explicit
`LuaTarget`. Blocks support local functions, initialized locals, calls and
a final return. Expressions include names, literals, calls, unary and binary
operators. `LuaSingleResult` forces a call to yield one value where Lua
would otherwise expand multiple results.

The printer preserves grouping, including right-associative power and
concatenation. It accepts native floor division only for Luau. Kotlin
integer division still requires its own lowering. Names must already be
valid portable ASCII identifiers. The backend will allocate names and
handle collisions. String literals take bytes and use fixed-width decimal
escapes for non-printable and non-ASCII bytes. Kotlin string encoding
remains a separate decision.

Run `./gradlew :lua:lua.ast:test` for the printer tests. To include syntax
and execution checks, supply an absolute directory containing `lua5.1`,
`luac5.1`, `luau` and `luau-compile` (or symlinks to them).

```bash
./gradlew :lua:lua.ast:test -PluaTestTools=/absolute/path/to/tools
```

The fixture builds the seating function directly from AST nodes. It checks
the printed result on both VMs, round-trips every byte and tests call
arity.

## Executable subset (1B.4b)

`IrModuleToLuaTransformer` supports a single parameterless `Unit` main
with calls to `kotlin.io.println` on `Int` expressions. Both block bodies
and expression bodies such as `fun main() = println(7)` work. Other top-level
functions take ordinary `Int` parameters and return one `Int` expression.
Expressions support constants, parameter references, direct calls and
`Int.plus` and `Int.minus`. Each arithmetic result is reduced to signed
32 bits using a bias and modulo. The intermediate sum or difference is
exact in binary64. This rule does not generalize to multiplication.

Symbols receive local names independent of source spelling. Callees precede
callers. Each function occupies one local in the script. To stay within
Lua 5.1's local limit, the compiler currently accepts at most 200 top-level
functions per script, including `main`, for both dialects. It rejects larger
inputs before writing output.

Recursion, default arguments, control flow, classes, strings and
general library calls are outside this subset. The executable example
uses the arithmetic part of the seating example. Its `require` guard and
export contract still need runtime and interop support.

To execute both compiler paths on both interpreters, use the tools directory
described above and run from the repository root.

```bash
./gradlew -PluaTestTools=/absolute/path/to/tools :compiler:tests-integration:test --tests '*LuaCompilerInvocationTest' \
  :kotlin-gradle-plugin:functionalTest --tests '*LuaFrontendTest'
```

Without this property the tests check compilation and diagnostics only.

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
| `compiler/ir/serialization.lua` | Load common metadata with `loadLuaKlibs`. Lua KLIB writing and linking remain future work. |
| `lua/lua.frontend` | Extend the metadata foundation with shared source compilation. Gate external declarations and interop diagnostics on actual capabilities. |
| `compiler/ir/backend.lua` | Lower actualized IR and verify it. Future dialect-specific transformations follow shared lowering and precede AST construction. |
| `lua/lua.ast` | Represent the emitted syntax. Validate dialect-only constructs and print source with correct precedence and escaping. Keep runtime policy out of the printer. |
| `lua/lua.tests` | Expose Lua configuration to test generators. Later add explicit test backend selection and run shared Kotlin box cases for each dialect. Check source with the corresponding tools and execute it on the selected interpreter. |

`WebCliPipeline` illustrates phase composition. Its frontend selects JS or
Wasm sessions, its FIR-to-IR path uses JS platform descriptors and its KLIB
writer chooses JS or Wasm manifests. A Lua pipeline should share neutral
helpers only. Audit individual JS and Wasm passes for assumptions about
numbers, equality, object layout and imports before reuse.

## Proposed compatibility boundary

Investigate a shared Lua KLIB containing Kotlin metadata and pre-dialect IR.
Reuse `IrModuleSerializer` and `KotlinIrLinker` infrastructure where possible.
Late dialect selection is viable only if resolution, signatures, inline bodies,
intrinsics and serialized IR retain equivalent meaning. An inline function can
use a dialect-specific intrinsic even when its public signature mentions
only Kotlin types.

Before enabling cross-dialect consumption, specify manifest requirements,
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
4. **KMP target integration.** Wire the target and compilation model. Introduce KLIB writing,
   linking and metadata as soon as a dependency or source-set boundary
   requires them. For each enabled dialect, run a standalone source and a
   KMP project containing `commonMain`, Lua sources and an expect/actual pair.
   Assert the same output with the matching interpreter. Include negative
   tests for incompatible variants. Neither path alone completes this gate.
5. **Library and publication coverage.** Round-trip a local Maven publication
   with Gradle module metadata and verify transitive selection, incremental
   invalidation, compiler version compatibility and dialect matching.

For named targets such as `game` and `legacy`, plan distinct task names,
outputs and leaf source sets (`gameMain`, `legacyMain`) under shared
`luaMain` and `commonMain`, with analogous test trees. Check the single-target
case for redundant hierarchy nodes. `KotlinTargetAlreadyDeclaredChecker`
groups by preset name, and UKLIB fragment identity currently lacks Lua.
Address those constraints before enabling repeated targets. Distinguish
published variants by requirements, never by local target names alone.

## Open decisions

No ABI is frozen. Numeric and string semantics, object layout, generics,
coroutines, module resolution, runtime interop, external naming, standard
library packaging and binary compatibility all require experiments.
