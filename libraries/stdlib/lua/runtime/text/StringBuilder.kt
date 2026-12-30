/*
 * Copyright 2010-2018 JetBrains s.r.o. Use of this source code is governed by the Apache 2.0 license
 * that can be found in the LICENSE file.
 */

package kotlin.text

// Adapted from the Native/Wasm CharArray-backed implementation.

public actual class StringBuilder
private constructor(private var array: CharArray) : CharSequence, Appendable {

    public actual constructor() : this(10)

    public actual constructor(capacity: Int) : this(CharArray(capacity))

    public actual constructor(content: String) : this(content.toCharArray()) {
        _length = array.size
    }

    public actual constructor(content: CharSequence) : this(content.length) {
        append(content)
    }

    // Of CharSequence.
    private var _length: Int = 0

    actual override val length: Int
        get() = _length

    actual override fun get(index: Int): Char {
        checkElementIndex(index, _length)
        return array[index]
    }

    actual override fun subSequence(startIndex: Int, endIndex: Int): CharSequence = substring(startIndex, endIndex)

    // Of Appendable.
    @IgnorableReturnValue
    actual override fun append(value: Char): StringBuilder {
        ensureExtraCapacity(1)
        array[_length++] = value
        return this
    }

    @IgnorableReturnValue
    actual override fun append(value: CharSequence?): StringBuilder {
        // Kotlin/JVM processes null as if the argument was "null" char sequence.
        val toAppend = value ?: "null"
        return append(toAppend, 0, toAppend.length)
    }

    @IgnorableReturnValue
    actual override fun append(value: CharSequence?, startIndex: Int, endIndex: Int): StringBuilder =
            this.appendRange(value ?: "null", startIndex, endIndex)

    // Based on Apache Harmony implementation.
    @IgnorableReturnValue
    public actual fun reverse(): StringBuilder {
        if (this.length < 2) {
            return this
        }
        var end = _length - 1
        var front = 0
        var frontLeadingChar = array[0]
        var endTrailingChar = array[end]
        var allowFrontSurrogate = true
        var allowEndSurrogate = true
        while (front < _length / 2) {

            val frontTrailingChar = array[front + 1]
            val endLeadingChar = array[end - 1]
            val surrogateAtFront = allowFrontSurrogate && frontTrailingChar.isLowSurrogate() && frontLeadingChar.isHighSurrogate()
            if (surrogateAtFront && _length < 3) {
                return this
            }
            val surrogateAtEnd = allowEndSurrogate && endTrailingChar.isLowSurrogate() && endLeadingChar.isHighSurrogate()
            allowFrontSurrogate = true
            allowEndSurrogate = true
            when {
                surrogateAtFront && surrogateAtEnd -> {
                    // Both surrogates - just exchange them.
                    array[end] = frontTrailingChar
                    array[end - 1] = frontLeadingChar
                    array[front] = endLeadingChar
                    array[front + 1] = endTrailingChar
                    frontLeadingChar = array[front + 2]
                    endTrailingChar = array[end - 2]
                    front++
                    end--
                }
                !surrogateAtFront && !surrogateAtEnd -> {
                    // Neither surrogates - exchange only front/end.
                    array[end] = frontLeadingChar
                    array[front] = endTrailingChar
                    frontLeadingChar = frontTrailingChar
                    endTrailingChar = endLeadingChar
                }
                surrogateAtFront && !surrogateAtEnd -> {
                    // Surrogate only at the front -
                    // move the low part, the high part will be moved as a usual character on the next iteration.
                    array[end] = frontTrailingChar
                    array[front] = endTrailingChar
                    endTrailingChar = endLeadingChar
                    allowFrontSurrogate = false
                }
                !surrogateAtFront && surrogateAtEnd -> {
                    // Surrogate only at the end -
                    // move the high part, the low part will be moved as a usual character on the next iteration.
                    array[end] = frontLeadingChar
                    array[front] = endLeadingChar
                    frontLeadingChar = frontTrailingChar
                    allowEndSurrogate = false
                }
            }
            front++
            end--
        }
        if (_length % 2 == 1 && (!allowEndSurrogate || !allowFrontSurrogate)) {
            array[end] = if (allowFrontSurrogate) endTrailingChar else frontLeadingChar
        }
        return this
    }

    @IgnorableReturnValue
    public actual fun append(value: Any?): StringBuilder = append(value.toString())

    @IgnorableReturnValue
    public actual fun append(value: Boolean): StringBuilder = append(value.toString())

    @IgnorableReturnValue
    public fun append(value: Byte): StringBuilder = append(value.toString())

    @IgnorableReturnValue
    public fun append(value: Short): StringBuilder = append(value.toString())

    @IgnorableReturnValue
    public actual fun append(value: Int): StringBuilder = append(value.toString())

    @IgnorableReturnValue
    public actual fun append(value: Long): StringBuilder = append(value.toString())

    @IgnorableReturnValue
    public actual fun append(value: Float): StringBuilder = append(value.toString())

    @IgnorableReturnValue
    public actual fun append(value: Double): StringBuilder = append(value.toString())

    @IgnorableReturnValue
    public actual fun append(value: CharArray): StringBuilder {
        ensureExtraCapacity(value.size)
        value.copyInto(array, _length)
        _length += value.size
        return this
    }

    @IgnorableReturnValue
    public actual fun append(value: String?): StringBuilder {
        val toAppend = value ?: "null"
        ensureExtraCapacity(toAppend.length)
        toAppend.toCharArray(array, _length)
        _length += toAppend.length
        return this
    }

    public actual fun capacity(): Int = array.size

    public actual fun ensureCapacity(minimumCapacity: Int) {
        if (minimumCapacity <= array.size) return
        ensureCapacityInternal(minimumCapacity)
    }

    @SinceKotlin("1.4")
    public actual fun indexOf(string: String): Int {
        return (this as CharSequence).indexOf(string, startIndex = 0, ignoreCase = false)
    }

    @SinceKotlin("1.4")
    public actual fun indexOf(string: String, startIndex: Int): Int {
        if (string.isEmpty() && startIndex >= _length) return _length
        return (this as CharSequence).indexOf(string, startIndex, ignoreCase = false)
    }

    @SinceKotlin("1.4")
    public actual fun lastIndexOf(string: String): Int {
        if (string.isEmpty()) return _length
        return (this as CharSequence).lastIndexOf(string, startIndex = lastIndex, ignoreCase = false)
    }

    @SinceKotlin("1.4")
    public actual fun lastIndexOf(string: String, startIndex: Int): Int {
        if (string.isEmpty() && startIndex >= _length) return _length
        return (this as CharSequence).lastIndexOf(string, startIndex, ignoreCase = false)
    }

    @IgnorableReturnValue
    public actual fun insert(index: Int, value: Boolean): StringBuilder = insert(index, value.toString())

    @IgnorableReturnValue
    public fun insert(index: Int, value: Byte): StringBuilder = insert(index, value.toString())

    @IgnorableReturnValue
    public fun insert(index: Int, value: Short): StringBuilder = insert(index, value.toString())

    @IgnorableReturnValue
    public actual fun insert(index: Int, value: Int): StringBuilder = insert(index, value.toString())

    @IgnorableReturnValue
    public actual fun insert(index: Int, value: Long): StringBuilder = insert(index, value.toString())

    @IgnorableReturnValue
    public actual fun insert(index: Int, value: Float): StringBuilder = insert(index, value.toString())

    @IgnorableReturnValue
    public actual fun insert(index: Int, value: Double): StringBuilder = insert(index, value.toString())

    @IgnorableReturnValue
    public actual fun insert(index: Int, value: Char): StringBuilder {
        checkPositionIndex(index, _length)
        ensureExtraCapacity(1)
        val newLastIndex = lastIndex + 1
        for (i in newLastIndex downTo index + 1) {
            array[i] = array[i - 1]
        }
        array[index] = value
        _length++
        return this
    }

    @IgnorableReturnValue
    public actual fun insert(index: Int, value: CharArray): StringBuilder {
        checkPositionIndex(index, _length)
        ensureExtraCapacity(value.size)

        array.copyInto(array, startIndex = index, endIndex = _length, destinationOffset = index + value.size)
        value.copyInto(array, destinationOffset = index)

        _length += value.size
        return this
    }

    @IgnorableReturnValue
    public actual fun insert(index: Int, value: CharSequence?): StringBuilder {
        // Kotlin/JVM inserts the "null" string if the argument is null.
        val toInsert = value ?: "null"
        return insertRange(index, toInsert, 0, toInsert.length)
    }

    @IgnorableReturnValue
    public actual fun insert(index: Int, value: Any?): StringBuilder = insert(index, value.toString())

    @IgnorableReturnValue
    public actual fun insert(index: Int, value: String?): StringBuilder {
        val toInsert = value ?: "null"
        checkPositionIndex(index, _length)
        ensureExtraCapacity(toInsert.length)
        array.copyInto(array, startIndex = index, endIndex = _length, destinationOffset = index + toInsert.length)
        toInsert.toCharArray(array, index)
        _length += toInsert.length
        return this
    }

    public actual fun setLength(newLength: Int) {
        if (newLength < 0) {
            throw IllegalArgumentException("Negative new length: $newLength.")
        }

        if (newLength > _length) {
            array.fill('\u0000', _length, if (newLength > array.size) array.size else newLength)
        }
        ensureCapacity(newLength)
        _length = newLength
    }

    public actual fun substring(startIndex: Int, endIndex: Int): String {
        checkBoundsIndexes(startIndex, endIndex, _length)
        return array.concatToString(startIndex, endIndex)
    }

    @SinceKotlin("1.4")
    public actual fun substring(startIndex: Int): String {
        return substring(startIndex, _length)
    }

    public actual fun trimToSize() {
        if (_length < array.size)
            array = array.copyOf(_length)
    }

    override fun toString(): String = array.concatToString(0, _length)

    public operator fun set(index: Int, value: Char) {
        checkElementIndex(index, _length)
        array[index] = value
    }

    @SinceKotlin("1.4")
    @IgnorableReturnValue
    public fun setRange(startIndex: Int, endIndex: Int, value: String): StringBuilder {
        checkReplaceRange(startIndex, endIndex, _length)

        val coercedEndIndex = if (endIndex > _length) _length else endIndex
        val lengthDiff = value.length - (coercedEndIndex - startIndex)
        ensureExtraCapacity(lengthDiff)
        array.copyInto(array, startIndex = coercedEndIndex, endIndex = _length, destinationOffset = startIndex + value.length)
        var replaceIndex = startIndex
        for (index in 0 until value.length) array[replaceIndex++] = value[index]
        _length += lengthDiff

        return this
    }

    @SinceKotlin("1.4")
    @IgnorableReturnValue
    public fun deleteAt(index: Int): StringBuilder {
        checkElementIndex(index, _length)
        array.copyInto(array, startIndex = index + 1, endIndex = _length, destinationOffset = index)
        --_length
        return this
    }

    @SinceKotlin("1.4")
    @IgnorableReturnValue
    public fun deleteRange(startIndex: Int, endIndex: Int): StringBuilder {
        checkReplaceRange(startIndex, endIndex, _length)

        val coercedEndIndex = if (endIndex > _length) _length else endIndex
        array.copyInto(array, startIndex = coercedEndIndex, endIndex = _length, destinationOffset = startIndex)
        _length -= coercedEndIndex - startIndex
        return this
    }

    @SinceKotlin("1.4")
    public fun toCharArray(destination: CharArray, destinationOffset: Int = 0, startIndex: Int = 0, endIndex: Int = this.length) {
        checkBoundsIndexes(startIndex, endIndex, _length)
        checkBoundsIndexes(destinationOffset, destinationOffset + endIndex - startIndex, destination.size)

        array.copyInto(destination, destinationOffset, startIndex, endIndex)
    }

    @SinceKotlin("1.4")
    @IgnorableReturnValue
    public fun appendRange(value: CharArray, startIndex: Int, endIndex: Int): StringBuilder {
        checkBoundsIndexes(startIndex, endIndex, value.size)
        val extraLength = endIndex - startIndex
        ensureExtraCapacity(extraLength)
        value.copyInto(array, _length, startIndex, endIndex)
        _length += extraLength
        return this
    }

    @SinceKotlin("1.4")
    @IgnorableReturnValue
    public fun appendRange(value: CharSequence, startIndex: Int, endIndex: Int): StringBuilder {
        checkBoundsIndexes(startIndex, endIndex, value.length)
        val extraLength = endIndex - startIndex
        ensureExtraCapacity(extraLength)
        (value as? String)?.let {
            it.toCharArray(array, _length, startIndex, endIndex)
            _length += extraLength
            return this
        }
        var index = startIndex
        while (index < endIndex)
            array[_length++] = value[index++]
        return this
    }

    @SinceKotlin("1.4")
    @IgnorableReturnValue
    public fun insertRange(index: Int, value: CharSequence, startIndex: Int, endIndex: Int): StringBuilder {
        checkPositionIndex(index, _length)
        checkBoundsIndexes(startIndex, endIndex, value.length)
        val extraLength = endIndex - startIndex
        ensureExtraCapacity(extraLength)

        array.copyInto(array, startIndex = index, endIndex = _length, destinationOffset = index + extraLength)
        var from = startIndex
        var to = index
        while (from < endIndex) {
            array[to++] = value[from++]
        }

        _length += extraLength
        return this
    }

    @SinceKotlin("1.4")
    @IgnorableReturnValue
    public fun insertRange(index: Int, value: CharArray, startIndex: Int, endIndex: Int): StringBuilder {
        checkPositionIndex(index, _length)
        checkBoundsIndexes(startIndex, endIndex, value.size)

        val extraLength = endIndex - startIndex
        ensureExtraCapacity(extraLength)
        array.copyInto(array, startIndex = index, endIndex = _length, destinationOffset = index + extraLength)
        value.copyInto(array, startIndex = startIndex, endIndex = endIndex, destinationOffset = index)

        _length += extraLength
        return this
    }

    // ---------------------------- private ----------------------------

    private fun checkElementIndex(index: Int, size: Int) {
        if (index < 0 || index >= size) throw IndexOutOfBoundsException()
    }

    private fun checkPositionIndex(index: Int, size: Int) {
        if (index < 0 || index > size) throw IndexOutOfBoundsException()
    }

    private fun checkBoundsIndexes(startIndex: Int, endIndex: Int, size: Int) {
        if (startIndex < 0 || endIndex > size) throw IndexOutOfBoundsException()
        if (startIndex > endIndex) throw IllegalArgumentException()
    }

    private fun ensureExtraCapacity(n: Int) {
        ensureCapacityInternal(_length + n)
    }

    private fun ensureCapacityInternal(minCapacity: Int) {
        if (minCapacity < 0) throw Error("StringBuilder capacity overflow")
        if (minCapacity > array.size) {
            val grown = array.size + (array.size shr 1)
            array = array.copyOf(if (grown < minCapacity) minCapacity else grown)
        }
    }

    private fun checkReplaceRange(startIndex: Int, endIndex: Int, length: Int) {
        if (startIndex < 0 || startIndex > length) {
            throw IndexOutOfBoundsException("startIndex: $startIndex, length: $length")
        }
        if (startIndex > endIndex) {
            throw IllegalArgumentException("startIndex($startIndex) > endIndex($endIndex)")
        }
    }
}

@SinceKotlin("1.9")
@kotlin.internal.InlineOnly
@IgnorableReturnValue
public actual inline fun StringBuilder.append(value: Byte): StringBuilder = this.append(value)

@SinceKotlin("1.9")
@kotlin.internal.InlineOnly
@IgnorableReturnValue
public actual inline fun StringBuilder.append(value: Short): StringBuilder = this.append(value)

@SinceKotlin("1.9")
@kotlin.internal.InlineOnly
@IgnorableReturnValue
public actual inline fun StringBuilder.insert(index: Int, value: Byte): StringBuilder = this.insert(index, value)

@SinceKotlin("1.9")
@kotlin.internal.InlineOnly
@IgnorableReturnValue
public actual inline fun StringBuilder.insert(index: Int, value: Short): StringBuilder = this.insert(index, value)

@SinceKotlin("1.3")
@IgnorableReturnValue
public actual fun StringBuilder.clear(): StringBuilder = apply { setLength(0) }

@kotlin.internal.InlineOnly
public actual inline operator fun StringBuilder.set(index: Int, value: Char): Unit = this.set(index, value)

@SinceKotlin("1.4")
@kotlin.internal.InlineOnly
@IgnorableReturnValue
public actual inline fun StringBuilder.setRange(startIndex: Int, endIndex: Int, value: String): StringBuilder =
        this.setRange(startIndex, endIndex, value)

@SinceKotlin("1.4")
@kotlin.internal.InlineOnly
@IgnorableReturnValue
public actual inline fun StringBuilder.deleteAt(index: Int): StringBuilder = this.deleteAt(index)

@SinceKotlin("1.4")
@kotlin.internal.InlineOnly
@IgnorableReturnValue
public actual inline fun StringBuilder.deleteRange(startIndex: Int, endIndex: Int): StringBuilder = this.deleteRange(startIndex, endIndex)

@SinceKotlin("1.4")
@Suppress("ACTUAL_FUNCTION_WITH_DEFAULT_ARGUMENTS")
@kotlin.internal.InlineOnly
public actual inline fun StringBuilder.toCharArray(destination: CharArray, destinationOffset: Int = 0, startIndex: Int = 0, endIndex: Int = this.length): Unit =
        this.toCharArray(destination, destinationOffset, startIndex, endIndex)

@SinceKotlin("1.4")
@kotlin.internal.InlineOnly
@IgnorableReturnValue
public actual inline fun StringBuilder.appendRange(value: CharArray, startIndex: Int, endIndex: Int): StringBuilder =
        this.appendRange(value, startIndex, endIndex)

@SinceKotlin("1.4")
@kotlin.internal.InlineOnly
@IgnorableReturnValue
public actual inline fun StringBuilder.appendRange(value: CharSequence, startIndex: Int, endIndex: Int): StringBuilder =
        this.appendRange(value, startIndex, endIndex)

@SinceKotlin("1.4")
@kotlin.internal.InlineOnly
@IgnorableReturnValue
public actual inline fun StringBuilder.insertRange(index: Int, value: CharArray, startIndex: Int, endIndex: Int): StringBuilder =
        this.insertRange(index, value, startIndex, endIndex)

@SinceKotlin("1.4")
@kotlin.internal.InlineOnly
@IgnorableReturnValue
public actual inline fun StringBuilder.insertRange(index: Int, value: CharSequence, startIndex: Int, endIndex: Int): StringBuilder =
        this.insertRange(index, value, startIndex, endIndex)

/** Appends [value] to this [StringBuilder], followed by a line feed character (`\n`). */
@IgnorableReturnValue
@SinceKotlin("1.9")
@kotlin.internal.InlineOnly
public actual inline fun StringBuilder.appendLine(value: Byte): StringBuilder = append(value).appendLine()

/** Appends [value] to this [StringBuilder], followed by a line feed character (`\n`). */
@IgnorableReturnValue
@SinceKotlin("1.9")
@kotlin.internal.InlineOnly
public actual inline fun StringBuilder.appendLine(value: Short): StringBuilder = append(value).appendLine()

/** Appends [value] to this [StringBuilder], followed by a line feed character (`\n`). */
@IgnorableReturnValue
@SinceKotlin("1.9")
@kotlin.internal.InlineOnly
public actual inline fun StringBuilder.appendLine(value: Int): StringBuilder = append(value).appendLine()

/** Appends [value] to this [StringBuilder], followed by a line feed character (`\n`). */
@IgnorableReturnValue
@SinceKotlin("1.9")
@kotlin.internal.InlineOnly
public actual inline fun StringBuilder.appendLine(value: Long): StringBuilder = append(value).appendLine()

/** Appends [value] to this [StringBuilder], followed by a line feed character (`\n`). */
@IgnorableReturnValue
@SinceKotlin("1.9")
@kotlin.internal.InlineOnly
public actual inline fun StringBuilder.appendLine(value: Float): StringBuilder = append(value).appendLine()

/** Appends [value] to this [StringBuilder], followed by a line feed character (`\n`). */
@IgnorableReturnValue
@SinceKotlin("1.9")
@kotlin.internal.InlineOnly
public actual inline fun StringBuilder.appendLine(value: Double): StringBuilder = append(value).appendLine()
