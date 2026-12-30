/*
 * Copyright 2010-2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.text

import kotlin.contracts.InvocationKind
import kotlin.contracts.contract

public actual fun String.substring(startIndex: Int): String = substring(startIndex, length)

public actual fun String.substring(startIndex: Int, endIndex: Int): String =
    slice(startIndex, endIndex)

public fun CharSequence.substring(startIndex: Int, endIndex: Int = length): String =
    subSequence(startIndex, endIndex).toString()

/**
 * Iterator for characters of the given char sequence.
 */
public operator fun CharSequence.iterator(): CharIterator = object : CharIterator() {
    private var index = 0

    public override fun nextChar(): Char = get(index++)

    public override fun hasNext(): Boolean = index < length
}

/**
 * Returns the range of valid character indices for this char sequence.
 */
public val CharSequence.indices: IntRange
    get() = 0..length - 1

public fun CharSequence.isNotEmpty(): Boolean = length > 0

public fun CharSequence.getOrNull(index: Int): Char? =
    if (index >= 0 && index < length) get(index) else null

public inline fun CharSequence.getOrElse(index: Int, defaultValue: (Int) -> Char): Char =
    if (index >= 0 && index < length) get(index) else defaultValue(index)

public fun CharSequence.isBlank(): Boolean {
    for (i in indices) if (!this[i].isWhitespace()) return false
    return true
}

public fun CharSequence.isNotBlank(): Boolean = !isBlank()

@kotlin.internal.InlineOnly
public inline fun CharSequence?.isNullOrEmpty(): Boolean {
    contract {
        returns(false) implies (this@isNullOrEmpty != null)
    }

    return this == null || this.length == 0
}

@kotlin.internal.InlineOnly
public inline fun CharSequence?.isNullOrBlank(): Boolean {
    contract {
        returns(false) implies (this@isNullOrBlank != null)
    }

    return this == null || this.isBlank()
}

@kotlin.internal.InlineOnly
public inline fun String?.orEmpty(): String = this ?: ""

@SinceKotlin("1.3")
@kotlin.internal.InlineOnly
public inline fun <C, R> C.ifEmpty(defaultValue: () -> R): R where C : CharSequence, C : R {
    contract {
        callsInPlace(defaultValue, InvocationKind.AT_MOST_ONCE)
    }
    return if (isEmpty()) defaultValue() else this
}

@SinceKotlin("1.3")
@kotlin.internal.InlineOnly
public inline fun <C, R> C.ifBlank(defaultValue: () -> R): R where C : CharSequence, C : R {
    contract {
        callsInPlace(defaultValue, InvocationKind.AT_MOST_ONCE)
    }
    return if (isBlank()) defaultValue() else this
}

public fun CharSequence.hasSurrogatePairAt(index: Int): Boolean {
    return index in 0..length - 2
            && this[index].isHighSurrogate()
            && this[index + 1].isLowSurrogate()
}

public fun CharSequence.commonPrefixWith(other: CharSequence, ignoreCase: Boolean = false): String {
    val thisLength = this.length
    val otherLength = other.length
    val shortestLength = if (thisLength < otherLength) thisLength else otherLength

    var i = 0
    while (i < shortestLength && this[i].equals(other[i], ignoreCase = ignoreCase)) {
        i++
    }
    if (this.hasSurrogatePairAt(i - 1) || other.hasSurrogatePairAt(i - 1)) {
        i--
    }
    return subSequence(0, i).toString()
}

public fun CharSequence.commonSuffixWith(other: CharSequence, ignoreCase: Boolean = false): String {
    val thisLength = this.length
    val otherLength = other.length
    val shortestLength = if (thisLength < otherLength) thisLength else otherLength

    var i = 0
    while (i < shortestLength && this[thisLength - i - 1].equals(other[otherLength - i - 1], ignoreCase = ignoreCase)) {
        i++
    }
    if (this.hasSurrogatePairAt(thisLength - i - 1) || other.hasSurrogatePairAt(otherLength - i - 1)) {
        i--
    }
    return subSequence(thisLength - i, thisLength).toString()
}

@SinceKotlin("1.5")
public fun String.toBooleanStrict(): Boolean = when (this) {
    "true" -> true
    "false" -> false
    else -> throw IllegalArgumentException("The string doesn't represent a boolean value: $this")
}

@SinceKotlin("1.5")
public fun String.toBooleanStrictOrNull(): Boolean? = when (this) {
    "true" -> true
    "false" -> false
    else -> null
}

public fun CharSequence.trimStart(): CharSequence {
    var start = 0
    while (start < length && this[start].isWhitespace()) start++
    return subSequence(start, length)
}

public fun CharSequence.trimEnd(): CharSequence {
    var end = length
    while (end > 0 && this[end - 1].isWhitespace()) end--
    return subSequence(0, end)
}

public fun CharSequence.trim(): CharSequence {
    var start = 0
    var end = length
    while (start < end && this[start].isWhitespace()) start++
    while (start < end && this[end - 1].isWhitespace()) end--
    return subSequence(start, end)
}

public fun String.trimStart(): String = (this as CharSequence).trimStart().toString()

public fun String.trimEnd(): String = (this as CharSequence).trimEnd().toString()

public fun String.trim(): String = (this as CharSequence).trim().toString()

// From common kotlin/text/Strings.kt. CharArray.any stands in for CharArray.contains.
public inline fun CharSequence.trim(predicate: (Char) -> Boolean): CharSequence {
    var startIndex = 0
    var endIndex = length - 1
    var startFound = false

    while (startIndex <= endIndex) {
        val index = if (!startFound) startIndex else endIndex
        val match = predicate(this[index])

        if (!startFound) {
            if (!match)
                startFound = true
            else
                startIndex += 1
        } else {
            if (!match)
                break
            else
                endIndex -= 1
        }
    }

    return subSequence(startIndex, endIndex + 1)
}

public inline fun String.trim(predicate: (Char) -> Boolean): String =
    (this as CharSequence).trim(predicate).toString()

public inline fun CharSequence.trimStart(predicate: (Char) -> Boolean): CharSequence {
    for (index in this.indices)
        if (!predicate(this[index]))
            return subSequence(index, length)

    return ""
}

public inline fun String.trimStart(predicate: (Char) -> Boolean): String =
    (this as CharSequence).trimStart(predicate).toString()

public inline fun CharSequence.trimEnd(predicate: (Char) -> Boolean): CharSequence {
    for (index in this.indices.reversed())
        if (!predicate(this[index]))
            return subSequence(0, index + 1)

    return ""
}

public inline fun String.trimEnd(predicate: (Char) -> Boolean): String =
    (this as CharSequence).trimEnd(predicate).toString()

public fun CharSequence.trim(vararg chars: Char): CharSequence = trim { ch -> chars.any { it == ch } }

public fun String.trim(vararg chars: Char): String = trim { ch -> chars.any { it == ch } }

public fun CharSequence.trimStart(vararg chars: Char): CharSequence = trimStart { ch -> chars.any { it == ch } }

public fun String.trimStart(vararg chars: Char): String = trimStart { ch -> chars.any { it == ch } }

public fun CharSequence.trimEnd(vararg chars: Char): CharSequence = trimEnd { ch -> chars.any { it == ch } }

public fun String.trimEnd(vararg chars: Char): String = trimEnd { ch -> chars.any { it == ch } }

public fun CharSequence.padEnd(length: Int, padChar: Char = ' '): CharSequence {
    if (length < 0)
        throw IllegalArgumentException("Desired length $length is less than zero.")
    if (length <= this.length)
        return this.subSequence(0, this.length)

    val sb = StringBuilder(length)
    sb.append(this)
    for (i in 1..(length - this.length))
        sb.append(padChar)
    return sb
}

public fun String.padEnd(length: Int, padChar: Char = ' '): String =
    (this as CharSequence).padEnd(length, padChar).toString()

private fun CharSequence.checkedCount(n: Int): Int {
    if (n < 0) throw IllegalArgumentException("Requested character count $n is less than zero.")
    return if (n > length) length else n
}

public fun CharSequence.take(n: Int): CharSequence = subSequence(0, checkedCount(n))

public fun CharSequence.takeLast(n: Int): CharSequence = subSequence(length - checkedCount(n), length)

public fun CharSequence.drop(n: Int): CharSequence = subSequence(checkedCount(n), length)

public fun CharSequence.dropLast(n: Int): CharSequence = subSequence(0, length - checkedCount(n))

public fun String.take(n: Int): String = substring(0, checkedCount(n))

public fun String.takeLast(n: Int): String = substring(length - checkedCount(n), length)

public fun String.drop(n: Int): String = substring(checkedCount(n), length)

public fun String.dropLast(n: Int): String = substring(0, length - checkedCount(n))

/**
 * Returns a subsequence of this char sequence.
 *
 * This extension is chosen only for invocation with old-named parameters.
 * Replace parameter names with the same as those of [CharSequence.subSequence].
 */
@kotlin.internal.InlineOnly
@Suppress("EXTENSION_SHADOWED_BY_MEMBER") // false warning
@Deprecated("Use parameters named startIndex and endIndex.", ReplaceWith("subSequence(startIndex = start, endIndex = end)"))
@DeprecatedSinceKotlin(warningSince = "1.0", errorSince = "2.3")
public inline fun String.subSequence(start: Int, end: Int): CharSequence = subSequence(start, end)

@SinceKotlin("1.4")
public actual fun String?.toBoolean(): Boolean = equals("true", ignoreCase = true)
