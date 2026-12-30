/*
 * Copyright 2010-2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.collections

import kotlin.random.Random

@PublishedApi
@SinceKotlin("1.3")
@kotlin.internal.InlineOnly
internal actual inline fun <E> buildListInternal(builderAction: MutableList<E>.() -> Unit): List<E> {
    return ArrayList<E>().apply(builderAction).build()
}

@PublishedApi
@SinceKotlin("1.3")
@kotlin.internal.InlineOnly
internal actual inline fun <E> buildListInternal(capacity: Int, builderAction: MutableList<E>.() -> Unit): List<E> {
    return ArrayList<E>(capacity).apply(builderAction).build()
}

public fun <T> listOf(vararg elements: T): List<T> = if (elements.size > 0) elements.asList() else emptyList()

@SinceKotlin("1.9")
@Suppress("UNCHECKED_CAST")
public fun <T> listOf(element: T): List<T> = ArrayAsList(arrayOf<Any?>(element), 0, 1) as List<T>

@kotlin.internal.InlineOnly
public inline fun <T> listOf(): List<T> = emptyList()

public fun <T> Array<out T>.asList(): List<T> = ArrayAsList(this, 0, size)

internal fun <T> Array<out T>.asCollection(): Collection<T> = asList()

// A view of Kotlin array storage. All indices here are logical, zero-based indices.
internal class ArrayAsList<T>(
    private val array: Array<out T>,
    private val offset: Int,
    override val size: Int,
) : List<T>, RandomAccess {
    override fun get(index: Int): T {
        if (index < 0 || index >= size) throw IndexOutOfBoundsException("index: $index, size: $size")
        return array[offset + index]
    }

    override fun isEmpty(): Boolean = size == 0

    override fun contains(element: T): Boolean = indexOf(element) >= 0

    override fun containsAll(elements: Collection<T>): Boolean {
        for (element in elements) if (!contains(element)) return false
        return true
    }

    override fun indexOf(element: T): Int {
        for (index in 0 until size) if (array[offset + index] == element) return index
        return -1
    }

    override fun lastIndexOf(element: T): Int {
        for (index in size - 1 downTo 0) if (array[offset + index] == element) return index
        return -1
    }

    override fun subList(fromIndex: Int, toIndex: Int): List<T> {
        if (fromIndex < 0 || toIndex > size) throw IndexOutOfBoundsException("fromIndex: $fromIndex, toIndex: $toIndex, size: $size")
        if (fromIndex > toIndex) throw IllegalArgumentException("fromIndex: $fromIndex > toIndex: $toIndex")
        return ArrayAsList(array, offset + fromIndex, toIndex - fromIndex)
    }

    override fun iterator(): Iterator<T> = listIterator()
    override fun listIterator(): ListIterator<T> = listIterator(0)
    override fun listIterator(index: Int): ListIterator<T> {
        if (index < 0 || index > size) throw IndexOutOfBoundsException("index: $index, size: $size")
        if (size == 0) return EmptyIterator
        return ArrayListIterator(this, index)
    }

    override fun equals(other: Any?): Boolean {
        if (other === this) return true
        if (other !is List<*> || size != other.size) return false
        val iterator = other.iterator()
        for (element in this) if (element != iterator.next()) return false
        return true
    }

    override fun hashCode(): Int {
        var result = 1
        for (element in this) result = 31 * result + (element?.hashCode() ?: 0)
        return result
    }

    override fun toString(): String {
        var result = "["
        for (index in 0 until size) {
            if (index != 0) result += ", "
            val element = get(index)
            result += if (element === this) "(this Collection)" else element.toString()
        }
        return result + "]"
    }
}

internal class ArrayListIterator<T>(private val list: List<T>, private var index: Int) : ListIterator<T> {
    override fun hasNext(): Boolean = index < list.size
    override fun hasPrevious(): Boolean = index > 0
    override fun nextIndex(): Int = index
    override fun previousIndex(): Int = index - 1

    override fun next(): T {
        if (!hasNext()) throw NoSuchElementException()
        return list[index++]
    }

    override fun previous(): T {
        if (!hasPrevious()) throw NoSuchElementException()
        return list[--index]
    }
}

@kotlin.internal.InlineOnly
public inline fun <T> mutableListOf(): MutableList<T> = ArrayList()

public fun <T> mutableListOf(vararg elements: T): MutableList<T> =
    if (elements.size > 0) ArrayList(elements.asList()) else ArrayList()

@kotlin.internal.InlineOnly
public inline fun <T> arrayListOf(): ArrayList<T> = ArrayList()

public fun <T> arrayListOf(vararg elements: T): ArrayList<T> =
    if (elements.size > 0) ArrayList(elements.asList()) else ArrayList()

/**
 * Creates a new read-only list with the specified [size], where each element is calculated by calling the specified
 * [init] function.
 *
 * The function [init] is called for each list element sequentially starting from the first one.
 * It should return the value for a list element given its index.
 *
 * @sample samples.collections.Collections.Lists.readOnlyListFromInitializer
 */
@SinceKotlin("1.1")
@kotlin.internal.InlineOnly
public inline fun <T> List(size: Int, init: (index: Int) -> T): List<T> = MutableList(size, init)

/**
 * Creates a new mutable list with the specified [size], where each element is calculated by calling the specified
 * [init] function.
 *
 * The function [init] is called for each list element sequentially starting from the first one.
 * It should return the value for a list element given its index.
 *
 * @sample samples.collections.Collections.Lists.mutableListFromInitializer
 */
@SinceKotlin("1.1")
@kotlin.internal.InlineOnly
public inline fun <T> MutableList(size: Int, init: (index: Int) -> T): MutableList<T> {
    val list = ArrayList<T>(size)
    repeat(size) { index -> list.add(init(index)) }
    return list
}

internal fun <T> List<T>.optimizeReadOnlyList() = when (size) {
    0 -> emptyList()
    1 -> listOf(this[0])
    else -> this
}

/**
 * Randomly shuffles elements in this list in-place.
 *
 * See: [A modern version of Fisher-Yates shuffle algorithm](https://en.wikipedia.org/wiki/Fisher%E2%80%93Yates_shuffle#The_modern_algorithm).
 */
@SinceKotlin("1.2")
public actual fun <T> MutableList<T>.shuffle(): Unit = shuffle(Random)

/**
 * Returns a new list with the elements of this collection randomly shuffled.
 */
@SinceKotlin("1.2")
public actual fun <T> Iterable<T>.shuffled(): List<T> = toMutableList().apply { shuffle() }

/**
 * Returns a new list with the elements of this list randomly shuffled
 * using the specified [random] instance as the source of randomness.
 */
@SinceKotlin("1.3")
public fun <T> Iterable<T>.shuffled(random: Random): List<T> = toMutableList().apply { shuffle(random) }

/**
 * Returns a new read-only list either of single given element, if it is not null, or empty list if the element is null. The returned list is serializable (JVM).
 * @sample samples.collections.Collections.Lists.listOfNotNull
 */
public fun <T : Any> listOfNotNull(element: T?): List<T> = if (element != null) listOf(element) else emptyList()

/**
 * Returns a new read-only list only of those given elements, that are not null.  The returned list is serializable (JVM).
 * @sample samples.collections.Collections.Lists.listOfNotNull
 */
public fun <T : Any> listOfNotNull(vararg elements: T?): List<T> = elements.filterNotNull()

/**
 * Fills the list with the provided [value].
 *
 * Each element in the list gets replaced with the [value].
 */
@SinceKotlin("1.2")
public actual fun <T> MutableList<T>.fill(value: T): Unit {
    for (index in 0..lastIndex) {
        this[index] = value
    }
}
