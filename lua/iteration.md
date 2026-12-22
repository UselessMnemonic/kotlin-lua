# Kotlin/Lua iteration

1C.2 handles [structured loops and jumps](README.md#executable-subset-1c2).
The following constraints guide future `for` support. The optimization and
adapter designs are proposals. No iterator ABI is fixed.

## Where to reuse Kotlin lowering

At Kotlin v2.5.0, [K/JS](../compiler/ir/backend.js/src/org/jetbrains/kotlin/ir/backend/js/JsLoweringPhases.kt)
runs `ForLoopsLowering` before `JsBlockDecomposerLowering`. They solve
different problems. The first recognizes desugared Kotlin iteration.
The second keeps statement-valued conditions in the right execution scope,
which also matters for ordinary `while` and `do…while`.

Start with the [common loop package](../compiler/ir/backend.common/src/org/jetbrains/kotlin/backend/common/lower/loops/).

* `ForLoopsLowering.kt` recognizes `FOR_LOOP` blocks, replaces the inner
  loop and retargets jumps. `HeaderProcessor.kt` inspects the iterator
  initializer and dispatches on header information. Both require
  `CommonBackendContext`. Lua currently supplies configuration, IR built-ins
  and diagnostics only. Evaluate extracting a smaller shared interface or
  providing the real backend services before duplicating header analysis.
* `IndexedGetLoopHeader.kt` retains element reads even for unused values.
  `WithIndexLoopHeader.kt` can reuse a zero-based induction variable.
  `IterableLoopHeader.kt` preserves iterator-based traversal.
* Inspect IR before and after the common pass. Its internal header processor and builder
  cannot be imported directly from another module. Where a numeric loop
  is proven safe, consider a shared hook before conversion to while IR.
  Preserve the evaluated first, inclusive last, step, emptiness guard,
  loop target and per-iteration binding. Avoid reconstructing a progression
  from an arbitrary counter loop.

Raw FIR already desugars `for` in the PSI and light-tree builders.
`FirForLoopChecker`, `Fir2IrVisitor` and `OriginUtils` are checkpoints for
testing which facts survive. Inspect both frontend paths before relying on
IR origins for dynamic iteration. If ordinary iterator or component
resolution loses native result positions, preserve that distinction during
resolution, before collapsing the source to a single value.

## Semantic boundaries

**Progressions.** Reuse common handlers for `..`, `..<`, `until`, `downTo`,
`step`, `reversed()` and `indices`. Start with Int. Evaluate operands once
in Kotlin order, validate steps even for empty inputs and preserve exact
termination at the endpoints. Reversing `1..10 step 2` starts at 9.
A native numeric loop must advance exactly once on continue. Prove Char
and unsigned cases separately. Do not iterate Long via inexact doubles.

**Arrays.** Kotlin Array, List, indices, withIndex and exported Kotlin
methods use zero-based indices. KArray stores logical size in `n`. Convert
`i` to key `i + 1` once at the storage boundary. Numeric traversal can
cache the array reference and visit keys 1 through `n`, exposing key minus
one for withIndex. Read each element at its turn, including intermediate
and trailing nil. Never derive length from `#` or `ipairs` or expose a null
sentinel. Preserve captured bindings. Only remove bounds checks with proof
for the same array and index. Arbitrary Lists need no contiguous storage.

**Kotlin iterables.** Obtain the iterator once, then call `hasNext()` and
`next()` in protocol order with observable effects, failures and mutation.
Keep typed destructuring on `componentN()`. Compare this baseline with a
shared generic-for step using iterator state and a one-based ordinal.
Only compiler-owned iterators are candidates for a fused success flag and
nullable payload. Elide map entries only if identity, mutation, escape,
order and custom behavior are preserved.

**Native interop.** [JS dynamic iteration](../libraries/stdlib/js/src/kotlin/dynamic.kt)
and [collection exports](../libraries/stdlib/js/runtime/collectionsInterop.kt)
illustrate separate import and export responsibilities. LuaTable and
dynamic keys remain unchanged, including zero and negative keys. Typed
`pairs` and `ipairs` adapters must work as materialized Kotlin iterables.
Direct consumption may retain the native calls when equivalent. Replacing
`pairs` with Luau generalized iteration could invoke `__iter`.
See [Luau table iteration](https://luau.org/performance/#optimized-table-iteration).

Preserve the full iterator initializer triple and the requested step
results independently (KL-016). An ignored middle position still consumes
a result. Only nil in the first position terminates native iteration.
Avoid single-result temporaries or parentheses around an expanding call.
A previously stored dynamic value already has one result. For exports,
consider a one-based ordinal before a nullable element, entry or key/value
pair. Adapter names, map shape and Luau `__iter` remain open.

## Validation gates

Add fixtures with each capability. Compare common behavior with JVM and JS
and execute both Lua dialects independently. Cover the boundaries above,
sparse native tables, false control values, stored versus direct calls,
nested labeled exits, finalizers, inline jumps and suspended loops. Verify
finalizers run once and resumption preserves the iterator and next step.

Compare optimized and fallback paths for results and call traces before
measuring allocations, elapsed time, output size and VM bytecode. Keep
dialect-specific choices measurement-driven.

Kahluanomicon references include KL-007, KL-009, KL-011–013, KL-016,
KL-024–025, KL-031, KL-038 and KL-042–044.
