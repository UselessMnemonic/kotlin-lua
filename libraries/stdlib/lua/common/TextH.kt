/*
 * Copyright 2010-2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.text

// Subset of common TextH.kt and common-non-jvm UnicodeProperties.kt needed by StringNumberConversions.
public expect fun String.toByte(): Byte
public expect fun String.toByte(radix: Int): Byte
public expect fun String.toShort(): Short
public expect fun String.toShort(radix: Int): Short
public expect fun String.toInt(): Int
public expect fun String.toInt(radix: Int): Int
public expect fun String.toLong(): Long
public expect fun String.toLong(radix: Int): Long

@PublishedApi
@IgnorableReturnValue
internal expect fun checkRadix(radix: Int): Int
internal expect fun digitOf(char: Char, radix: Int): Int
internal expect fun isDigitImpl(code: Int): Boolean
