# Kotlin/Lua library compatibility

Run these opt-in probes from the repository root after building the compiler distribution.
They need Bash 4.4+, curl, sha256sum, unzip, and the `lua5.1`, `lua5.3` and `luau` executables on PATH.
Set `KOTLIN_HOME` to use a distribution other than `dist/kotlinc`.

```bash
lua/compatibility/kotlin-result.sh
lua/compatibility/kotlinx-collections-immutable.sh
```

Each script downloads a pinned source archive from Maven Central. To run offline,
pass the path to the corresponding archive as the sole argument. Both paths
verify the SHA-256 before extraction. Sources and outputs live in a temporary
directory.

- [kotlin-result](https://github.com/michaelbull/kotlin-result) 2.3.1
  (`kotlin-result-2.3.1-sources.jar`) compiles all 17 common Kotlin files and
  reuses the portable `nativeMain` actual for `BindingException`. The consumer
  checks generic value-class results, inline mapping and the exception-driven
  short circuit in `binding`.
- [kotlinx.collections.immutable](https://github.com/Kotlin/kotlinx.collections.immutable)
  0.4.0 (`kotlinx-collections-immutable-js-0.4.0-sources.jar`) compiles all 45
  common Kotlin files. Its only `jsMain` actual implements the library's internal
  assertion helper in portable Kotlin. The consumer checks persistent vector
  updates across a 32-element boundary, set membership and map snapshots
  containing null values.

Each probe compiles unmodified sources to one KLIB for both PUC-Lua versions
and another for Luau. Each runtime executes a separately compiled consumer
that must print `OK`. This checks source compatibility and cross-module execution.
Gradle variant resolution and upstream publication of Lua artifacts are separate concerns.
