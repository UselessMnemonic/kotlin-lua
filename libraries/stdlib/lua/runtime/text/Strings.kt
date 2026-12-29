/*
 * Copyright 2010-2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.text

public fun String.substring(startIndex: Int): String = substring(startIndex, length)

public fun String.substring(startIndex: Int, endIndex: Int): String =
    slice(startIndex, endIndex)

public fun CharSequence.substring(startIndex: Int, endIndex: Int = length): String =
    subSequence(startIndex, endIndex).toString()

public val CharSequence.lastIndex: Int get() = length - 1

public fun CharSequence.isEmpty(): Boolean = length == 0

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
