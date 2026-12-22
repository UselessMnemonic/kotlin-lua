/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.lua.internal

// The native buffer is one-based. The Kotlin vararg starts at zero and can contain nils.
// TODO: Add @UsedFromCompilerGeneratedCode when built as part of the standard library.
@PublishedApi
internal fun appendResults(values: dynamic, size: Int, vararg results: dynamic): Int {
    var index = 0
    while (index < results.size) {
        values[size + index + 1] = results[index]
        index++
    }
    return size + results.size
}
