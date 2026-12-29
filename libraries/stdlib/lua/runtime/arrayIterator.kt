/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.lua.internal

internal class ArrayIterator<T>(private val array: Array<out T>) : Iterator<T> {
    private var index = 0

    override fun hasNext(): Boolean = index < array.size

    override fun next(): T {
        if (!hasNext()) throw NoSuchElementException()
        return array[index++]
    }
}

@PublishedApi
internal fun <T> arrayIterator(array: Array<out T>): Iterator<T> = ArrayIterator(array)
