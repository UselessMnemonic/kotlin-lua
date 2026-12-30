/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.collections

@Suppress("UNCHECKED_CAST")
internal fun <E> arrayOfUninitializedElements(size: Int): Array<E> {
    require(size >= 0) { "capacity must be non-negative." }
    return arrayOfNulls<Any?>(size) as Array<E>
}

internal fun <E> Array<E>.copyOfUninitializedElements(size: Int): Array<E> =
    copyInto(arrayOfUninitializedElements<E>(size), endIndex = if (size < this.size) size else this.size)

@Suppress("UNCHECKED_CAST")
internal fun <E> Array<E>.resetAt(index: Int) {
    this[index] = null as E
}

internal fun <E> Array<E>.resetRange(fromIndex: Int, toIndex: Int) {
    for (index in fromIndex until toIndex) resetAt(index)
}

@Suppress("UNCHECKED_CAST")
internal actual fun <T> arrayOfNulls(reference: Array<T>, size: Int): Array<T> = arrayOfNulls<Any>(size) as Array<T>

internal actual fun <T> terminateCollectionToArray(collectionSize: Int, array: Array<T>): Array<T> = array

@kotlin.internal.InlineOnly
@PublishedApi
/**
 * Returns a string representation of the contents of the subarray of the specified array as if it is [List].
 */
internal inline fun <T> Array<out T>.subarrayContentToString(offset: Int, length: Int, thisCollection: Collection<T>): String {
    val sb = StringBuilder(2 + length * 3)
    sb.append("[")
    var i = 0
    while (i < length) {
        if (i > 0) sb.append(", ")
        val nextElement = this[offset + i]
        if (nextElement === thisCollection) {
            sb.append("(this Collection)")
        } else {
            sb.append(nextElement)
        }
        i++
    }
    sb.append("]")
    return sb.toString()
}
