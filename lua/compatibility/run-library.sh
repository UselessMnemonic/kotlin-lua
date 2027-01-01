#!/usr/bin/env bash
# Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
# Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.

# Sourced by each compatibility probe with its pinned dependency and consumer.
set -euo pipefail

home=${KOTLIN_HOME:-"$here/../../dist/kotlinc"}
compiler="$home/bin/kotlinc-lua"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

jar=$artifact-$version-sources.jar
if [[ $# -eq 0 ]]; then
    curl -fsS "https://repo.maven.apache.org/maven2/$group_path/$artifact/$version/$jar" -o "$work/$jar"
else
    cp "$1" "$work/$jar"
fi
(
    cd "$work"
    echo "$checksum  $jar" | sha256sum -c -
    unzip -q "$jar" 'commonMain/*.kt' "$actuals/*.kt"
)

mapfile -t common < <(find "$work/commonMain" -name '*.kt' | sort)
common_sources=$(IFS=,; echo "${common[*]}")

build_library() {
    "$compiler" -lua-target "$1" -libraries "$stdlib" -Xverify-ir=error \
        -Xmulti-platform -Xcommon-sources="$common_sources" -Xexpect-actual-classes \
        "${compiler_options[@]}" \
        -output "$work/$artifact-$2.klib" "${common[@]}" "$work/$actuals"
}

run_consumer() {
    local output="$work/consumer-$1.lua"
    "$compiler" -lua-target "$1" -libraries "$stdlib:$work/$artifact-$2.klib" \
        -Xverify-ir=error -output "$output" "$here/$consumer"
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
