/*
 * Copyright 2010-2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.text

internal fun CharSequence.regionMatchesImpl(thisOffset: Int, other: CharSequence, otherOffset: Int, length: Int, ignoreCase: Boolean): Boolean {
    if ((otherOffset < 0) || (thisOffset < 0) || (thisOffset > this.length - length) || (otherOffset > other.length - length)) {
        return false
    }

    // The range check above remains valid for immutable strings.
    if (this is String && other is String) {
        for (index in 0 until length) {
            val a = codeUnit(thisOffset + index)
            val b = other.codeUnit(otherOffset + index)
            if (a != b && (!ignoreCase || !a.toChar().equals(b.toChar(), true))) return false
        }
        return true
    }
    for (index in 0 until length) {
        if (!this[thisOffset + index].equals(other[otherOffset + index], ignoreCase))
            return false
    }
    return true
}

public fun CharSequence.regionMatches(
    thisOffset: Int, other: CharSequence, otherOffset: Int, length: Int, ignoreCase: Boolean = false,
): Boolean = regionMatchesImpl(thisOffset, other, otherOffset, length, ignoreCase)

public fun String.regionMatches(
    thisOffset: Int, other: String, otherOffset: Int, length: Int, ignoreCase: Boolean = false,
): Boolean = regionMatchesImpl(thisOffset, other, otherOffset, length, ignoreCase)

public fun String?.equals(other: String?, ignoreCase: Boolean = false): Boolean {
    if (this == null) return other == null
    if (other == null) return false
    if (!ignoreCase) return this == other
    return length == other.length && regionMatchesImpl(0, other, 0, length, true)
}

public fun String.compareTo(other: String, ignoreCase: Boolean = false): Int {
    if (!ignoreCase) return compareTo(other)
    val size = if (length < other.length) length else other.length
    for (i in 0 until size) {
        val a = this[i].uppercaseChar().lowercaseChar()
        val b = other[i].uppercaseChar().lowercaseChar()
        if (a != b) return a.code - b.code
    }
    return length - other.length
}

public fun CharSequence.startsWith(char: Char, ignoreCase: Boolean = false): Boolean =
    isNotEmpty() && this[0].equals(char, ignoreCase)

public fun CharSequence.endsWith(char: Char, ignoreCase: Boolean = false): Boolean =
    isNotEmpty() && this[lastIndex].equals(char, ignoreCase)

public fun String.startsWith(prefix: String, ignoreCase: Boolean = false): Boolean =
    regionMatchesImpl(0, prefix, 0, prefix.length, ignoreCase)

public fun String.startsWith(prefix: String, startIndex: Int, ignoreCase: Boolean = false): Boolean =
    regionMatchesImpl(startIndex, prefix, 0, prefix.length, ignoreCase)

public fun String.endsWith(suffix: String, ignoreCase: Boolean = false): Boolean =
    regionMatchesImpl(length - suffix.length, suffix, 0, suffix.length, ignoreCase)

public fun CharSequence.startsWith(prefix: CharSequence, ignoreCase: Boolean = false): Boolean =
    regionMatchesImpl(0, prefix, 0, prefix.length, ignoreCase)

public fun CharSequence.startsWith(prefix: CharSequence, startIndex: Int, ignoreCase: Boolean = false): Boolean =
    regionMatchesImpl(startIndex, prefix, 0, prefix.length, ignoreCase)

public fun CharSequence.endsWith(suffix: CharSequence, ignoreCase: Boolean = false): Boolean =
    regionMatchesImpl(length - suffix.length, suffix, 0, suffix.length, ignoreCase)

public fun CharSequence.indexOf(char: Char, startIndex: Int = 0, ignoreCase: Boolean = false): Int {
    val first = if (startIndex < 0) 0 else startIndex
    for (i in first until length) {
        if (this[i].equals(char, ignoreCase)) return i
    }
    return -1
}

public fun CharSequence.lastIndexOf(char: Char, startIndex: Int = lastIndex, ignoreCase: Boolean = false): Int {
    val first = if (startIndex >= length) lastIndex else startIndex
    for (i in first downTo 0) {
        if (this[i].equals(char, ignoreCase)) return i
    }
    return -1
}

private fun CharSequence.findText(other: CharSequence, startIndex: Int, ignoreCase: Boolean, backwards: Boolean): Int {
    val size = other.length
    val last = length - size
    if (backwards) {
        val first = if (startIndex > last) last else startIndex
        for (i in first downTo 0) {
            if (regionMatchesImpl(i, other, 0, size, ignoreCase)) return i
        }
    } else {
        val first = if (startIndex < 0) 0 else startIndex
        for (i in first..last) {
            if (regionMatchesImpl(i, other, 0, size, ignoreCase)) return i
        }
    }
    return -1
}

public fun CharSequence.indexOf(string: String, startIndex: Int = 0, ignoreCase: Boolean = false): Int =
    findText(string, startIndex, ignoreCase, false)

public fun CharSequence.lastIndexOf(string: String, startIndex: Int = lastIndex, ignoreCase: Boolean = false): Int =
    findText(string, startIndex, ignoreCase, true)

public operator fun CharSequence.contains(other: CharSequence): Boolean = contains(other, false)

public fun CharSequence.contains(other: CharSequence, ignoreCase: Boolean): Boolean =
    findText(other, 0, ignoreCase, false) >= 0

public operator fun CharSequence.contains(char: Char): Boolean = contains(char, false)

public fun CharSequence.contains(char: Char, ignoreCase: Boolean): Boolean =
    indexOf(char, 0, ignoreCase) >= 0

private val STRING_CASE_INSENSITIVE_ORDER = Comparator<String> { a, b -> a.compareTo(b, ignoreCase = true) }

/**
 * A Comparator that orders strings ignoring character case.
 *
 * Note that this Comparator does not take locale into account,
 * and will result in an unsatisfactory ordering for certain locales.
 */
@SinceKotlin("1.2")
public actual val String.Companion.CASE_INSENSITIVE_ORDER: Comparator<String>
    get() = STRING_CASE_INSENSITIVE_ORDER
