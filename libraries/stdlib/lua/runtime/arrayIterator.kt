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

@PublishedApi
internal fun booleanArrayIterator(array: BooleanArray): BooleanIterator = object : BooleanIterator() {
    private var index = 0
    override fun hasNext() = index != array.size
    override fun nextBoolean(): Boolean = if (index != array.size) array[index++] else throw NoSuchElementException("$index")
}

@PublishedApi
internal fun byteArrayIterator(array: ByteArray): ByteIterator = object : ByteIterator() {
    private var index = 0
    override fun hasNext() = index != array.size
    override fun nextByte(): Byte = if (index != array.size) array[index++] else throw NoSuchElementException("$index")
}

@PublishedApi
internal fun shortArrayIterator(array: ShortArray): ShortIterator = object : ShortIterator() {
    private var index = 0
    override fun hasNext() = index != array.size
    override fun nextShort(): Short = if (index != array.size) array[index++] else throw NoSuchElementException("$index")
}

@PublishedApi
internal fun charArrayIterator(array: CharArray): CharIterator = object : CharIterator() {
    private var index = 0
    override fun hasNext() = index != array.size
    override fun nextChar(): Char = if (index != array.size) array[index++] else throw NoSuchElementException("$index")
}

@PublishedApi
internal fun intArrayIterator(array: IntArray): IntIterator = object : IntIterator() {
    private var index = 0
    override fun hasNext() = index != array.size
    override fun nextInt(): Int = if (index != array.size) array[index++] else throw NoSuchElementException("$index")
}

@PublishedApi
internal fun floatArrayIterator(array: FloatArray): FloatIterator = object : FloatIterator() {
    private var index = 0
    override fun hasNext() = index != array.size
    override fun nextFloat(): Float = if (index != array.size) array[index++] else throw NoSuchElementException("$index")
}

@PublishedApi
internal fun doubleArrayIterator(array: DoubleArray): DoubleIterator = object : DoubleIterator() {
    private var index = 0
    override fun hasNext() = index != array.size
    override fun nextDouble(): Double = if (index != array.size) array[index++] else throw NoSuchElementException("$index")
}

@PublishedApi
internal fun longArrayIterator(array: LongArray): LongIterator = object : LongIterator() {
    private var index = 0
    override fun hasNext() = index != array.size
    override fun nextLong(): Long = if (index != array.size) array[index++] else throw NoSuchElementException("$index")
}

@OptIn(ExperimentalUnsignedTypes::class)
@PublishedApi
internal fun uByteArrayIterator(array: UByteArray): Iterator<UByte> = array.asList().iterator()

@OptIn(ExperimentalUnsignedTypes::class)
@PublishedApi
internal fun uShortArrayIterator(array: UShortArray): Iterator<UShort> = array.asList().iterator()

@OptIn(ExperimentalUnsignedTypes::class)
@PublishedApi
internal fun uIntArrayIterator(array: UIntArray): Iterator<UInt> = array.asList().iterator()

@OptIn(ExperimentalUnsignedTypes::class)
@PublishedApi
internal fun uLongArrayIterator(array: ULongArray): Iterator<ULong> = array.asList().iterator()
