/*
 * Copyright 2010-2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.text

@Deprecated("Use uppercaseChar() instead.", ReplaceWith("uppercaseChar()"))
@DeprecatedSinceKotlin(warningSince = "1.5", errorSince = "2.1")
public actual fun Char.toUpperCase(): Char = uppercaseCharImpl()

@SinceKotlin("1.5")
public actual fun Char.uppercaseChar(): Char = uppercaseCharImpl()

@SinceKotlin("1.5")
public actual fun Char.uppercase(): String = uppercaseImpl()

@Deprecated("Use lowercaseChar() instead.", ReplaceWith("lowercaseChar()"))
@DeprecatedSinceKotlin(warningSince = "1.5", errorSince = "2.1")
public actual fun Char.toLowerCase(): Char = lowercaseCharImpl()

@SinceKotlin("1.5")
public actual fun Char.lowercaseChar(): Char = lowercaseCharImpl()

@SinceKotlin("1.5")
public actual fun Char.lowercase(): String = lowercaseImpl()

@SinceKotlin("1.5")
public actual fun Char.titlecaseChar(): Char = titlecaseCharImpl()

@SinceKotlin("1.5")
public actual fun Char.isISOControl(): Boolean {
    return this <= '\u001F' || this in '\u007F'..'\u009F'
}

public actual fun Char.isHighSurrogate(): Boolean = code in 0xd800..0xdbff

public actual fun Char.isLowSurrogate(): Boolean = code in 0xdc00..0xdfff
