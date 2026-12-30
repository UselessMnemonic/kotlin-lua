/*
 * Copyright 2010-2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.text

public fun Char.uppercaseChar(): Char = uppercaseCharImpl()

public fun Char.lowercaseChar(): Char = lowercaseCharImpl()

public fun Char.equals(other: Char, ignoreCase: Boolean = false): Boolean {
    if (this == other) return true
    if (!ignoreCase) return false
    val upper = uppercaseChar()
    val otherUpper = other.uppercaseChar()
    return upper == otherUpper || upper.lowercaseChar() == otherUpper.lowercaseChar()
}

public actual fun Char.isHighSurrogate(): Boolean = code in 0xd800..0xdbff

public actual fun Char.isLowSurrogate(): Boolean = code in 0xdc00..0xdfff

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
