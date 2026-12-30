/*
 * Copyright 2010-2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.text

internal fun binarySearchRange(array: IntArray, needle: Int): Int {
    var bottom = 0
    var top = array.size - 1
    var middle = -1
    var value = 0
    while (bottom <= top) {
        middle = (bottom + top) / 2
        value = array[middle]
        if (needle > value)
            bottom = middle + 1
        else if (needle == value)
            return middle
        else
            top = middle - 1
    }
    return middle - (if (needle < value) 1 else 0)
}

public fun Char.uppercaseChar(): Char = uppercaseCharImpl()

public fun Char.lowercaseChar(): Char = lowercaseCharImpl()

public fun Char.equals(other: Char, ignoreCase: Boolean = false): Boolean {
    if (this == other) return true
    if (!ignoreCase) return false
    val upper = uppercaseChar()
    val otherUpper = other.uppercaseChar()
    return upper == otherUpper || upper.lowercaseChar() == otherUpper.lowercaseChar()
}

public fun Char.isHighSurrogate(): Boolean = code in 0xd800..0xdbff

public fun Char.isLowSurrogate(): Boolean = code in 0xdc00..0xdfff

// Keep in sync with native-wasm/src/generated/_WhitespaceChars.kt.
public fun Char.isWhitespace(): Boolean {
    return code in 0x0009..0x000d
            || code in 0x001c..0x0020
            || code == 0x00a0
            || code > 0x1000 && (
                code == 0x1680
                || code in 0x2000..0x200a
                || code == 0x2028
                || code == 0x2029
                || code == 0x202f
                || code == 0x205f
                || code == 0x3000
            )
}

/**
 * Concatenates this Char and a String.
 *
 * @sample samples.text.Chars.plus
 */
@kotlin.internal.InlineOnly
public inline operator fun Char.plus(other: String): String = this.toString() + other
