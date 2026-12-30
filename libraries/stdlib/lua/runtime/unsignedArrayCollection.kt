/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.lua.internal

// The four unsigned arrays share the packed array length and expose boxed elements through Iterable.
@PublishedApi
internal fun unsignedArraySize(array: dynamic): Int = array.n

@PublishedApi
internal fun unsignedArrayIsEmpty(array: dynamic): Boolean = unsignedArraySize(array) == 0

@PublishedApi
internal fun unsignedArrayContains(array: Iterable<*>, element: Any?): Boolean {
    for (value in array) if (value == element) return true
    return false
}

@PublishedApi
internal fun unsignedArrayContainsAll(array: Iterable<*>, elements: Collection<*>): Boolean =
    elements.all { unsignedArrayContains(array, it) }
