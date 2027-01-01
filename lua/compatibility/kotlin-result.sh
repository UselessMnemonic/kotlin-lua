#!/usr/bin/env bash
# Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
# Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.

set -euo pipefail

here=$(cd "$(dirname "$0")" && pwd)
group_path=com/michael-bull/kotlin-result
artifact=kotlin-result
version=2.3.1
checksum=c41af7d33600a3b8372f1f06ff948e5c8576a306fb3c4d361058808b2a444b87
actuals=nativeMain
consumer=KotlinResult.kt
compiler_options=(
    -opt-in=kotlin.contracts.ExperimentalContracts
    -opt-in=com.github.michaelbull.result.annotation.UnsafeResultValueAccess
    -opt-in=com.github.michaelbull.result.annotation.UnsafeResultErrorAccess
)
source "$here/run-library.sh"
