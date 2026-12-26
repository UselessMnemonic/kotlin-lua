/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.lua.internal

// Signed storage, distinct classifiers at erased boundaries (KL-022).
internal class KUByte(val bits: Int) {
    override fun toString(): String = bits.toUByte().toString()
    override fun hashCode(): Int = bits
}

@PublishedApi
internal fun boxUByte(value: Int?): KUByte? = if (value == null) null else KUByte(value)

@PublishedApi
internal fun unboxUByte(value: KUByte?): Int? = value?.bits

internal class KUShort(val bits: Int) {
    override fun toString(): String = bits.toUShort().toString()
    override fun hashCode(): Int = bits
}

@PublishedApi
internal fun boxUShort(value: Int?): KUShort? = if (value == null) null else KUShort(value)

@PublishedApi
internal fun unboxUShort(value: KUShort?): Int? = value?.bits

internal class KUInt(val bits: Int) {
    override fun toString(): String = bits.toUInt().toString()
    override fun hashCode(): Int = bits
}

@PublishedApi
internal fun boxUInt(value: Int?): KUInt? = if (value == null) null else KUInt(value)

@PublishedApi
internal fun unboxUInt(value: KUInt?): Int? = value?.bits

@PublishedApi
internal fun uintFromNumber(value: Double): Int {
    if (value.isNaN() || value <= 0.0) return 0
    if (value >= 4294967295.0) return -1
    return if (value < 2147483648.0) value.toInt() else (value - 2147483648.0).toInt() + -2147483648
}
