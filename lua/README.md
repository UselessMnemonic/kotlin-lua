# Kotlin/Lua compiler architecture

## Decisions in Milestone 1A

Kotlin/Lua has one platform. `LuaPlatforms.defaultLuaPlatform` contains the
singleton `LuaPlatform` from `:core:language.targets`. Its platform name is
`Lua`. The platform carries neither a dialect nor a host. A mixed Lua and JS
source set is common and cannot use the web-only pipeline.

The only new module, `:lua:lua.config`, defines the platform factory and
`LuaTarget`. Like `JvmTarget`, each choice has an explicit spelling.
Like JS `EcmaVersion`, the choice lives in compiler configuration independently
of platform identity. The spellings `luau` and `5.1` identify Luau and PUC-Lua
5.1 respectively. Neither implies a superset of the other. Never compare enum
ordinals to infer capabilities. Roblox is a host for Luau. Choosing Luau
does not import Roblox APIs.

`CompilerConfiguration.luaTarget` is unset until selected. There is no
default, CLI flag, executable backend or supported Lua KLIB yet. Additional
Lua versions need their own implementation and validation. The legacy
`CommonPlatforms.defaultCommonPlatform` stays unchanged for compatibility.
The simple platform registry includes Lua. Statistics identify it explicitly.
Analysis API and JPS reject Lua until the corresponding services exist.

Regenerate the configuration key with
`./gradlew :lua:lua.config:generateConfigurationKeys`. Its source is
`LuaConfigurationKeysContainer` in `:compiler:config:configuration-keys-generator`.
Run `./gradlew :compiler:cli-base:test --tests '*LuaPlatformTest'` for the
identity and selection tests.

## Proposed stages

Introduce modules when they have consumers. The following names describe
responsibilities, not existing build targets.

| Module | Responsibility |
| --- | --- |
| `compiler/cli/cli-lua` | Generate options from `compiler/arguments` descriptions. Validate an explicit dialect before code generation. Keep source analysis and final linking separate. |
| `lua/lua.frontend` | Share a FIR session factory based on `AbstractFirKlibSessionFactory`. Register common imports and checks once. Gate external declarations and interop diagnostics on actual capabilities. |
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
intrinsics and serialized IR retain equivalent meaning. For example, an inline
function calling a host external can carry a host requirement into a consumer
even when its public signature mentions only Kotlin types.

Before enabling cross-dialect consumption, specify manifest requirements,
built-ins identity and `KlibPlatformChecker` rules. Check transitive requirements
before linking. Reject incompatible libraries or produce specialized variants
when a common representation loses information. Prove this with one neutral
library linked for both dialects and negative dialect and host dependency tests.
Include the selected dialect and relevant runtime and host inputs in final
output cache keys. Revisit frontend caches if those inputs affect analysis.

Prefer common Kotlin standard library sources and shared runtime contracts.
Keep dialect implementations separate where semantics differ. Supply host
bindings through explicit dependencies. A future Kotlin Multiplatform target
could expose a single Lua family with dialect configuration and resolve
variants according to the compatibility rules established above.

## Open decisions

No ABI is frozen. Numeric and string semantics, object layout, generics,
coroutines, module resolution, runtime interop, external naming, standard
library packaging and binary compatibility all require experiments.
