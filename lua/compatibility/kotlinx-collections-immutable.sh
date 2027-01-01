#!/usr/bin/env bash
# Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
# Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.

set -euo pipefail

here=$(cd "$(dirname "$0")" && pwd)
group_path=org/jetbrains/kotlinx
artifact=kotlinx-collections-immutable-js
version=0.4.0
checksum=c483d276ed69d2a24dbbee95493c48a4e0aece2273b770d7e53642b1c2360032
actuals=jsMain
consumer=ImmutableCollections.kt
compiler_options=()
source "$here/run-library.sh"
