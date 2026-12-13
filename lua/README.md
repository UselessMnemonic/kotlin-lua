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
default, dialect CLI flag, executable backend or supported Lua KLIB yet. Additional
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
  There is no Lua preset, DSL entry point, compile task or stdlib dependency.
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
  alongside the platform attribute. Consumers request the compiler's
  `LuaTarget.description`. An exact match takes precedence over an explicit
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

## Proposed stages

Introduce modules when they have consumers. The following names describe
responsibilities, not existing build targets.

| Module | Responsibility |
| --- | --- |
| `compiler/cli/cli-lua` | Generate options from `compiler/arguments` descriptions. Validate an explicit dialect before code generation. Keep source analysis and final linking separate. |
| `lua/lua.frontend` | Extend the metadata foundation with shared source compilation and Lua checks. Gate external declarations and interop diagnostics on actual capabilities. |
| `compiler/ir/backend.lua` | Use FIR-to-IR, IR validation, `CommonBackendContext` and applicable common lowerings. Run dialect-specific transformations after shared semantic lowering and before AST construction. |
| `lua/lua.ast` | Represent the emitted syntax. Validate dialect-only constructs and print source with correct precedence and escaping. Keep runtime policy out of the printer. |
| `lua/lua.tests` | Add explicit test backend selection and run shared Kotlin box cases for each dialect. Check source with the corresponding tools and execute it on the selected interpreter. |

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

1. **1B – frontend and task inputs.** Define dialect selection once in
   `compiler/arguments`. Generate CLI and typed Gradle options with the
   same spellings and compiler validation. Implement Lua FIR and
   FIR-to-IR for both invocation paths. Resolve a version-matched compiler
   classpath through KGP and execute via the shared compiler entry point.
   Exercise named main/test compilations and common metadata in a fixture
   before exposing a public `lua(...)` DSL. Do not invoke a local distribution
   from published tasks.
2. **First executable milestone – both paths required.** Implement the
   minimal shared lowering, emission and runtime. Introduce KLIB writing,
   linking and metadata as soon as a dependency or source-set boundary
   requires them. For each enabled dialect, run a standalone source and a
   KMP project containing `commonMain`, Lua sources and an expect/actual pair.
   Assert the same output with the matching interpreter. Include negative
   tests for incompatible variants. Neither path alone completes this gate.
3. **Library and publication coverage.** Round-trip a local Maven publication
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
