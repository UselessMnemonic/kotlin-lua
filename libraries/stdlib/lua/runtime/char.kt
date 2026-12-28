/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.lua.internal

/** Only erased Kotlin values need a distinct classifier. */
internal class KChar(val value: Char) {
    override fun equals(other: Any?): Boolean = other is KChar && value == other.value
    override fun hashCode(): Int = value.code
    override fun toString(): String = charToString(value)
}

@PublishedApi
internal fun boxChar(value: Char?): KChar? = if (value == null) null else KChar(value)

@PublishedApi
internal fun unboxChar(value: KChar?): Char? = value?.value

@PublishedApi
internal fun charToString(value: Char?): String {
    if (value == null) return "null"
    val code = value.code
    return if (code < 128) String(char(code), false) else String(char(code % 256, code ushr 8), true)
}
