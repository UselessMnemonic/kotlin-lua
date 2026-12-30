/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

@file:OptIn(ExperimentalUnsignedTypes::class)

package kotlin.collections

private external fun getmetatable(table: dynamic): dynamic
private external fun setmetatable(table: dynamic, metatable: dynamic): dynamic
private external fun rawget(table: dynamic, key: dynamic): dynamic

// Native table.move may bypass __index and __newindex. Pass it the physical storage.
private val storageKey = emptyArray<Any?>()

internal fun arrayStorage(array: dynamic): dynamic = rawget(array, storageKey) ?: array

// Signed and unsigned elements of the same width have the same stored bits. A second table
// forwards reads and writes while retaining its own Kotlin array identity.
@PublishedApi
internal fun arrayView(source: dynamic, target: dynamic): dynamic {
    val existing = rawget(source, target)
    if (existing != null) return existing

    val view: dynamic = emptyArray<Any?>()
    val metatable: dynamic = emptyArray<Any?>()
    // Keep physical reads shared, but dispatch collection methods on the view.
    metatable.__index = { _: dynamic, key: dynamic -> rawget(source, key) ?: target.__index(view, key) }
    metatable.__newindex = source
    metatable.__metatable = target
    view.n = source.n
    view[storageKey] = source
    view[getmetatable(source)] = source
    source[target] = view
    return setmetatable(view, metatable)
}

@PublishedApi
internal val byteArrayMetatable = getmetatable(ByteArray(0))

@PublishedApi
internal val uByteArrayMetatable = getmetatable(UByteArray(0))

@PublishedApi
internal val shortArrayMetatable = getmetatable(ShortArray(0))

@PublishedApi
internal val uShortArrayMetatable = getmetatable(UShortArray(0))

@PublishedApi
internal val intArrayMetatable = getmetatable(IntArray(0))

@PublishedApi
internal val uIntArrayMetatable = getmetatable(UIntArray(0))

@PublishedApi
internal val longArrayMetatable = getmetatable(LongArray(0))

@PublishedApi
internal val uLongArrayMetatable = getmetatable(ULongArray(0))
