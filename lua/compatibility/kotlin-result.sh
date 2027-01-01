#!/usr/bin/env bash
# Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
# Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.

set -euo pipefail

here=$(cd "$(dirname "$0")" && pwd)
home=${KOTLIN_HOME:-"$here/../../dist/kotlinc"}
compiler="$home/bin/kotlinc-lua"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

jar=kotlin-result-2.3.1-sources.jar
if [[ $# -eq 0 ]]; then
    curl -fsS "https://repo.maven.apache.org/maven2/com/michael-bull/kotlin-result/kotlin-result/2.3.1/$jar" -o "$work/$jar"
else
    cp "$1" "$work/$jar"
fi
(
    cd "$work"
    echo "c41af7d33600a3b8372f1f06ff948e5c8576a306fb3c4d361058808b2a444b87  $jar" | sha256sum -c -
    unzip -q "$jar" 'commonMain/*.kt' 'nativeMain/*.kt'
)

mapfile -t common < <(find "$work/commonMain" -name '*.kt' | sort)
common_sources=$(IFS=,; echo "${common[*]}")

build_library() {
    "$compiler" -lua-target "$1" -libraries "$stdlib" -Xverify-ir=error \
        -Xmulti-platform -Xcommon-sources="$common_sources" -Xexpect-actual-classes \
        -opt-in=kotlin.contracts.ExperimentalContracts \
        -opt-in=com.github.michaelbull.result.annotation.UnsafeResultValueAccess \
        -opt-in=com.github.michaelbull.result.annotation.UnsafeResultErrorAccess \
        -output "$work/kotlin-result-$2.klib" "${common[@]}" "$work/nativeMain"
}

run_consumer() {
    local output="$work/consumer-$1.lua"
    "$compiler" -lua-target "$1" -libraries "$stdlib:$work/kotlin-result-$2.klib" \
        -Xverify-ir=error -output "$output" "$here/KotlinResult.kt"
    local result
    result=$("$3" "$output")
    if [[ $result != OK ]]; then
        echo "$3 produced unexpected output: $result" >&2
        exit 1
    fi
    echo "$3 passed"
}

# Both PUC-Lua targets consume the same library binary.
stdlib="$home/lib/kotlin-stdlib-common.klib:$home/lib/kotlin-stdlib-lua.klib"
build_library 5.1 lua
run_consumer 5.1 lua lua5.1
run_consumer 5.3 lua lua5.3

stdlib="$home/lib/kotlin-stdlib-common.klib:$home/lib/kotlin-stdlib-luau.klib"
build_library luau luau
run_consumer luau luau luau
