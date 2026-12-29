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
