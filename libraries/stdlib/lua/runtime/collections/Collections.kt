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
 * Searches this list or its range for the provided [element] using the binary search algorithm.
 * The list is expected to be sorted in ascending order according to the Comparable natural ordering of its elements;
 * otherwise, the result is undefined.
 *
 * If the list contains multiple elements equal to [element], there is no guarantee which one will be found.
 *
 * If you need to find the first or the last occurrence of an element,
 * refer to the [binarySearch] with a custom comparison function.
 *
 * `null` value is considered to be less than any non-null value.
 *
 * @return the index of the element, if it is contained in the list within the specified range;
 * otherwise, the inverted insertion index `(-insertion index - 1)`.
 * The insertion index is defined as the index at which the element should be inserted,
 * so that the list (or the specified subrange of the list) still remains sorted.
 * Thus, if the returned index is `>= 0`, then the element is present at this index;
 * otherwise, the element could be inserted at `index.inv()` to maintain the sorted order.
 * @sample samples.collections.Collections.Lists.binarySearchFoundNotFound
 * @sample samples.collections.Collections.Lists.binarySearchFindOrInsert
 * @sample samples.collections.Collections.Lists.binarySearchOnComparable
 * @sample samples.collections.Collections.Lists.binarySearchRepeatingElements
 * @sample samples.collections.Collections.Lists.binarySearchWithBoundaries
 */
public fun <T : Comparable<T>> List<T?>.binarySearch(element: T?, fromIndex: Int = 0, toIndex: Int = size): Int {
    rangeCheck(size, fromIndex, toIndex)

    var low = fromIndex
    var high = toIndex - 1

    while (low <= high) {
        val mid = (low + high).ushr(1) // safe from overflows
        val midVal = get(mid)
        val cmp = compareValues(midVal, element)

        if (cmp < 0)
            low = mid + 1
        else if (cmp > 0)
            high = mid - 1
        else
            return mid // key found
    }
    return -(low + 1)  // key not found
}

/**
 * Searches this list or its range for the provided [element] using the binary search algorithm.
 * The list is expected to be sorted in ascending order according to the specified [comparator];
 * otherwise, the result is undefined.
 *
 * If the list contains multiple elements equal to the specified [element], there is no guarantee which one will be found.
 *
 * If you need to find the first or the last occurrence of an element,
 * refer to the [binarySearch] with a custom comparison function.
 *
 * `null` value is considered to be less than any non-null value.
 *
 * @return the index of the element, if it is contained in the list within the specified range;
 * otherwise, the inverted insertion index `(-insertion index - 1)`.
 * The insertion index is defined as the index at which the element should be inserted,
 * so that the list (or the specified subrange of the list) still remains sorted according to the specified [comparator].
 * Thus, if the returned index is `>= 0`, then the element is present at this index;
 * otherwise, the element could be inserted at `index.inv()` to maintain the sorted order.
 * @sample samples.collections.Collections.Lists.binarySearchWithComparator
 */
public fun <T> List<T>.binarySearch(element: T, comparator: Comparator<in T>, fromIndex: Int = 0, toIndex: Int = size): Int {
    rangeCheck(size, fromIndex, toIndex)

    var low = fromIndex
    var high = toIndex - 1

    while (low <= high) {
        val mid = (low + high).ushr(1) // safe from overflows
        val midVal = get(mid)
        val cmp = comparator.compare(midVal, element)

        if (cmp < 0)
            low = mid + 1
        else if (cmp > 0)
            high = mid - 1
        else
            return mid // key found
    }
    return -(low + 1)  // key not found
}

/**
 * Searches this list or its range for an element having the key returned by the specified [selector] function
 * equal to the provided [key] value using the binary search algorithm.
 * The list is expected to be sorted into ascending order according to the Comparable natural ordering of keys of its elements;
 * otherwise, the result is undefined.
 *
 * If the list contains multiple elements with the specified [key], there is no guarantee which one will be found.
 *
 * If you need to find the first or the last occurrence of an element,
 * refer to the [binarySearch] with a custom comparison function.
 *
 * `null` value is considered to be less than any non-null value.
 *
 * @return the index of the element with the specified [key], if it is contained in the list within the specified range;
 * otherwise, the inverted insertion index `(-insertion index - 1)`.
 * The insertion index is defined as the index at which the element should be inserted,
 * so that the list (or the specified subrange of the list) still remains sorted.
 * Thus, if the returned index is `>= 0`, then the element is present at this index;
 * otherwise, the element could be inserted at `index.inv()` to maintain the sorted order.
 * @sample samples.collections.Collections.Lists.binarySearchByKey
 */
public inline fun <T, K : Comparable<K>> List<T>.binarySearchBy(
    key: K?,
    fromIndex: Int = 0,
    toIndex: Int = size,
    crossinline selector: (T) -> K?
): Int =
    binarySearch(fromIndex, toIndex) { compareValues(selector(it), key) }

/**
 * Searches this list or its range for an element for which the given [comparison] function returns zero using the binary search algorithm.
 *
 * The list is expected to be sorted so that the signs of the [comparison] function's return values ascend on the list elements,
 * i.e. negative values come before zero and zeroes come before positive values.
 * Otherwise, the result is undefined.
 *
 * If the list contains multiple elements for which [comparison] returns zero, there is no guarantee which one will be found.
 *
 * If you need to find the first or the last occurrence of an element,
 * use this [binarySearch] with a custom comparison function. See sample for an example.
 *
 * @param comparison function that returns zero when called on the list element being searched.
 * On the elements coming before the target element, the function must return negative values;
 * on the elements coming after the target element, the function must return positive values.
 *
 * @return the index of the found element, if it is contained in the list within the specified range;
 * otherwise, the inverted insertion index `(-insertion index - 1)`.
 * The insertion index is defined as the index at which the element should be inserted,
 * so that the list (or the specified subrange of list) still remains sorted.
 * Thus, if the returned index is `>= 0`, then the element is present at this index;
 * otherwise, the element could be inserted at `index.inv()` to maintain the sorted order.
 * @sample samples.collections.Collections.Lists.binarySearchWithComparisonFunction
 * @sample samples.collections.Collections.Lists.binarySearchWithComparisonFunctionLowerBoundUpperBound
 */
public fun <T> List<T>.binarySearch(fromIndex: Int = 0, toIndex: Int = size, comparison: (T) -> Int): Int {
    rangeCheck(size, fromIndex, toIndex)

    var low = fromIndex
    var high = toIndex - 1

    while (low <= high) {
        val mid = (low + high).ushr(1) // safe from overflows
        val midVal = get(mid)
        val cmp = comparison(midVal)

        if (cmp < 0)
            low = mid + 1
        else if (cmp > 0)
            high = mid - 1
        else
            return mid // key found
    }
    return -(low + 1)  // key not found
}

/**
 * Checks that `from` and `to` are in
 * the range of [0..size] and throws an appropriate exception, if they aren't.
 */
private fun rangeCheck(size: Int, fromIndex: Int, toIndex: Int) {
    when {
        fromIndex > toIndex -> throw IllegalArgumentException("fromIndex ($fromIndex) is greater than toIndex ($toIndex).")
        fromIndex < 0 -> throw IndexOutOfBoundsException("fromIndex ($fromIndex) is less than zero.")
        toIndex > size -> throw IndexOutOfBoundsException("toIndex ($toIndex) is greater than size ($size).")
    }
}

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
