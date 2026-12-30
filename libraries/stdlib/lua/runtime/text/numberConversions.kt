/*
 * Copyright 2010-2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.text

public actual fun String.toByte(): Byte = toByteOrNull() ?: numberFormatError(this)
public actual fun String.toByte(radix: Int): Byte = toByteOrNull(radix) ?: numberFormatError(this)
public actual fun String.toShort(): Short = toShortOrNull() ?: numberFormatError(this)
public actual fun String.toShort(radix: Int): Short = toShortOrNull(radix) ?: numberFormatError(this)
public actual fun String.toInt(): Int = toIntOrNull() ?: numberFormatError(this)
public actual fun String.toInt(radix: Int): Int = toIntOrNull(radix) ?: numberFormatError(this)
public actual fun String.toLong(): Long = toLongOrNull() ?: numberFormatError(this)
public actual fun String.toLong(radix: Int): Long = toLongOrNull(radix) ?: numberFormatError(this)

@IgnorableReturnValue
@PublishedApi
internal actual fun checkRadix(radix: Int): Int {
    if (radix !in 2..36) {
        throw IllegalArgumentException("radix $radix was not in valid range 2..36")
    }
    return radix
}

internal actual fun digitOf(char: Char, radix: Int): Int = when {
    char >= '0' && char <= '9' -> char - '0'
    char >= 'A' && char <= 'Z' -> char - 'A' + 10
    char >= 'a' && char <= 'z' -> char - 'a' + 10
    char < '\u0080' -> -1
    char >= '\uFF21' && char <= '\uFF3A' -> char - '\uFF21' + 10 // full-width latin capital letter
    char >= '\uFF41' && char <= '\uFF5A' -> char - '\uFF41' + 10 // full-width latin small letter
    else -> digitToIntImpl(char.code)
}.let { if (it >= radix) -1 else it }

/**
 * Returns a string representation of this [Byte] value in the specified [radix].
 *
 * @throws IllegalArgumentException when [radix] is not a valid radix for number to string conversion.
 */
@SinceKotlin("1.2")
public actual fun Byte.toString(radix: Int): String = this.toInt().toString(radix)

/**
 * Returns a string representation of this [Short] value in the specified [radix].
 *
 * @throws IllegalArgumentException when [radix] is not a valid radix for number to string conversion.
 */
@SinceKotlin("1.2")
public actual fun Short.toString(radix: Int): String = this.toInt().toString(radix)

/**
 * Returns a string representation of this [Int] value in the specified [radix].
 *
 * @throws IllegalArgumentException when [radix] is not a valid radix for number to string conversion.
 */
@SinceKotlin("1.2")
public actual fun Int.toString(radix: Int): String {
    val isNegative = this < 0
    val absValue = if (isNegative) -this else this
    val absValueString = uintToString(absValue, checkRadix(radix))

    return if (isNegative) "-$absValueString" else absValueString
}

/**
 * Returns a string representation of this [Long] value in the specified [radix].
 *
 * @throws IllegalArgumentException when [radix] is not a valid radix for number to string conversion.
 */
@SinceKotlin("1.2")
public actual fun Long.toString(radix: Int): String {
    val isNegative = this < 0
    val absValue = if (isNegative) -this else this
    val absValueString = ulongToString(absValue, checkRadix(radix))

    return if (isNegative) "-$absValueString" else absValueString
}

/**
 * Returns a string representation of this [UByte] value in the specified [radix].
 *
 * @throws IllegalArgumentException when [radix] is not a valid radix for number to string conversion.
 */
@SinceKotlin("1.5")
public fun UByte.toString(radix: Int): String = this.toInt().toString(radix)

/**
 * Returns a string representation of this [UShort] value in the specified [radix].
 *
 * @throws IllegalArgumentException when [radix] is not a valid radix for number to string conversion.
 */
@SinceKotlin("1.5")
public fun UShort.toString(radix: Int): String = this.toInt().toString(radix)


/**
 * Returns a string representation of this [UInt] value in the specified [radix].
 *
 * @throws IllegalArgumentException when [radix] is not a valid radix for number to string conversion.
 */
@SinceKotlin("1.5")
public fun UInt.toString(radix: Int): String = uintToString(this.toInt(), checkRadix(radix))

/**
 * Returns a string representation of this [ULong] value in the specified [radix].
 *
 * @throws IllegalArgumentException when [radix] is not a valid radix for number to string conversion.
 */
@SinceKotlin("1.5")
public fun ULong.toString(radix: Int): String = ulongToString(this.toLong(), checkRadix(radix))

// As in Kotlin/Wasm, unsigned magnitudes also cover Int.MIN_VALUE and Long.MIN_VALUE.
private fun uintToString(value: Int, base: Int): String {
    var magnitude = value.toUInt()
    if (base == 10) return magnitude.toString()
    if (value in 0 until base) return value.getChar().toString()

    val buffer = CharArray(UInt.SIZE_BITS)
    val radix = base.toUInt()
    var index = buffer.size
    while (magnitude != 0u) {
        buffer[--index] = (magnitude % radix).toInt().getChar()
        magnitude /= radix
    }
    return buffer.concatToString(index)
}

private fun ulongToString(value: Long, base: Int): String {
    var magnitude = value.toULong()
    if (base == 10) return magnitude.toString()
    if (value in 0L until base.toLong()) return value.toInt().getChar().toString()

    val buffer = CharArray(ULong.SIZE_BITS)
    val radix = base.toULong()
    var index = buffer.size
    while (magnitude != 0uL) {
        buffer[--index] = (magnitude % radix).toInt().getChar()
        magnitude /= radix
    }
    return buffer.concatToString(index)
}

private fun Int.getChar() = if (this < 10) '0' + this else 'a' + (this - 10)
