# Kotlin/Lua library compatibility

Run this opt-in probe from the repository root after building the compiler distribution.
It needs Bash 4+, curl, sha256sum, unzip, and the `lua5.1`, `lua5.3` and `luau` executables on PATH.
Set `KOTLIN_HOME` to use a distribution other than `dist/kotlinc`.

```bash
lua/compatibility/kotlin-result.sh
```

The script downloads [kotlin-result](https://github.com/michaelbull/kotlin-result)
2.3.1 sources from Maven Central. To run offline, pass the path to
`kotlin-result-2.3.1-sources.jar` as the sole argument. Both paths verify the
pinned SHA-256 before extraction. Sources and outputs live in a temporary directory.

The probe compiles all 17 common Kotlin files unchanged. It reuses the library's
portable `nativeMain` actual for `BindingException`, an ordinary Kotlin exception.
One KLIB serves both PUC-Lua versions and another serves Luau. Each runtime
executes a separately compiled consumer that checks generic value-class results,
inline mapping and the exception-driven short circuit in `binding`. Each must print
`OK`.

This checks source compatibility and cross-module execution. It does not test
Gradle variant resolution or imply that the upstream library publishes Lua artifacts.
