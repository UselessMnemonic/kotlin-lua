/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin

import kotlin.lua.LuaName
import kotlin.lua.LuaQualifier
import kotlin.lua.LuaString
import kotlin.lua.toUtf8

public actual fun Double.isNaN(): Boolean = this != this
public actual fun Float.isNaN(): Boolean = this != this
public actual fun Double.isInfinite(): Boolean = this == Double.POSITIVE_INFINITY || this == Double.NEGATIVE_INFINITY
public actual fun Float.isInfinite(): Boolean = this == Float.POSITIVE_INFINITY || this == Float.NEGATIVE_INFINITY
public actual fun Double.isFinite(): Boolean = !isNaN() && !isInfinite()
public actual fun Float.isFinite(): Boolean = !isNaN() && !isInfinite()

// Use an explicit byte order and signed 32-bit words so no native 64-bit integer is required.
@LuaQualifier("string")
private external val pack: ((LuaString, Double) -> LuaString)?

@LuaQualifier("string")
@LuaName("pack")
private external fun packWord(format: LuaString, low: Int): LuaString

@LuaQualifier("string")
@LuaName("pack")
private external fun packWords(format: LuaString, low: Int, high: Int): LuaString

@LuaQualifier("string")
@LuaName("unpack")
private external fun unpackWord(format: LuaString, bytes: LuaString, position: Int): Int

@LuaQualifier("string")
@LuaName("unpack")
private external fun unpackNumber(format: LuaString, bytes: LuaString): Double

@LuaQualifier("math")
private external fun frexp(value: Double): dynamic

private external fun select(index: Int, vararg results: dynamic): Int

@LuaQualifier("math")
private external fun ldexp(value: Double, exponent: Int): Double

@LuaQualifier("math")
private external fun floor(value: Double): Double

@SinceKotlin("1.2")
public actual fun Double.toBits(): Long = if (isNaN()) 0x7ff8000000000000L else toRawBits()

@SinceKotlin("1.2")
public actual fun Double.toRawBits(): Long {
    val encode = pack
    if (encode != null) {
        val bytes = encode("<d".toUtf8(), this)
        val low = unpackWord("<i4".toUtf8(), bytes, 1)
        val high = unpackWord("<i4".toUtf8(), bytes, 5)
        return (high.toLong() shl 32) or (low.toLong() and 0xffffffffL)
    }

    // Stock Lua 5.1 exposes no NaN payload. Use the canonical bits on this arithmetic path.
    if (isNaN()) return 0x7ff8000000000000L
    val sign = if (this < 0.0 || (this == 0.0 && 1.0 / this < 0.0)) Long.MIN_VALUE else 0L
    if (this == 0.0) return sign
    if (isInfinite()) return sign or 0x7ff0000000000000L
    val x = if (this < 0.0) -this else this
    val exponent = select(2, *frexp(x)) + 1022
    if (exponent <= 0) return sign or ldexp(x, 1074).toLong()
    val fraction = ldexp(x, 1075 - exponent) - 4503599627370496.0
    return sign or (exponent.toLong() shl 52) or fraction.toLong()
}

@SinceKotlin("1.2")
public actual fun Double.Companion.fromBits(bits: Long): Double {
    if (pack != null) {
        val bytes = packWords("<i4i4".toUtf8(), bits.toInt(), (bits shr 32).toInt())
        return unpackNumber("<d".toUtf8(), bytes)
    }
    val exponent = (bits ushr 52).toInt() and 0x7ff
    val fraction = (bits and 0xfffffffffffffL).toDouble()
    val magnitude = when (exponent) {
        0 -> ldexp(fraction, -1074)
        0x7ff -> if (fraction == 0.0) Double.POSITIVE_INFINITY else Double.NaN
        else -> ldexp(fraction + 4503599627370496.0, exponent - 1075)
    }
    return if (bits < 0L) -magnitude else magnitude
}

@SinceKotlin("1.2")
public actual fun Float.toBits(): Int = if (isNaN()) 0x7fc00000 else toRawBits()

@SinceKotlin("1.2")
public actual fun Float.toRawBits(): Int {
    val encode = pack
    if (encode != null) return unpackWord("<i4".toUtf8(), encode("<f".toUtf8(), toDouble()), 1)
    if (isNaN()) return 0x7fc00000
    val sign = if (this < 0f || (this == 0f && 1f / this < 0f)) Int.MIN_VALUE else 0
    if (this == 0f) return sign
    val x = if (this < 0f) -toDouble() else toDouble()
    if (x >= 3.4028235677973366E38) return sign or 0x7f800000

    // A Lua number can carry more precision than Float. Round the significand to nearest,
    // ties to even. Addition propagates a carry into the exponent at binade boundaries.
    val exponent = select(2, *frexp(x)) + 126
    val scaled = if (exponent <= 0) ldexp(x, 149) else ldexp(x, 150 - exponent)
    val whole = floor(scaled).toInt()
    val remainder = scaled - whole
    val rounded = if (remainder > 0.5 || (remainder == 0.5 && whole and 1 != 0)) whole + 1 else whole
    return sign or (if (exponent <= 0) rounded else ((exponent - 1) shl 23) + rounded)
}

@SinceKotlin("1.2")
public actual fun Float.Companion.fromBits(bits: Int): Float {
    if (pack != null) return unpackNumber("<f".toUtf8(), packWord("<i4".toUtf8(), bits)).toFloat()
    val exponent = (bits ushr 23) and 0xff
    val fraction = (bits and 0x7fffff).toDouble()
    val magnitude = when (exponent) {
        0 -> ldexp(fraction, -149)
        0xff -> if (fraction == 0.0) Double.POSITIVE_INFINITY else Double.NaN
        else -> ldexp(fraction + 8388608.0, exponent - 150)
    }
    return if (bits < 0) -magnitude.toFloat() else magnitude.toFloat()
}
