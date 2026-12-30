/*
 * Copyright 2010-2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin

// As in Kotlin/Wasm, unsigned magnitudes also cover Int.MIN_VALUE and Long.MIN_VALUE.
internal actual fun uintToString(value: Int, base: Int): String {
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

internal actual fun ulongToString(value: Long, base: Int): String {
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
