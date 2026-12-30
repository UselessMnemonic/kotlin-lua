/*
 * Copyright 2010-2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.math

import kotlin.lua.internal.rawPow

// Like native-wasm, preserve the sign of zero in sign(). Subtract from positive zero
// in abs() to normalize either signed zero to +0.0.

@SinceKotlin("1.2")
public actual fun abs(x: Double): Double = if (x <= 0.0) 0.0 - x else x

@SinceKotlin("1.2")
public actual fun sign(x: Double): Double = when {
    x.isNaN() -> Double.NaN
    x > 0.0 -> 1.0
    x < 0.0 -> -1.0
    else -> x
}

@SinceKotlin("1.2")
public actual fun min(a: Double, b: Double): Double = minOf(a, b)

@SinceKotlin("1.2")
public actual fun max(a: Double, b: Double): Double = maxOf(a, b)

@SinceKotlin("1.2")
public actual fun Double.pow(x: Double): Double = when {
    x == 0.0 -> 1.0
    // Lua may return 1 for 1 ^ NaN and (+/-1) ^ (+/-infinity).
    x.isNaN() || (x.isInfinite() && abs(this) == 1.0) -> Double.NaN
    else -> rawPow(this, x)
}

@SinceKotlin("1.2")
public actual fun Double.pow(n: Int): Double = pow(n.toDouble())

@SinceKotlin("1.2")
public actual val Double.absoluteValue: Double get() = abs(this)

@SinceKotlin("1.2")
public actual val Double.sign: Double get() = sign(this)

@SinceKotlin("1.2")
public actual fun Double.withSign(sign: Double): Double =
    if (sign.compareTo(0.0) < 0) -abs(this) else abs(this)

@SinceKotlin("1.2")
public actual fun Double.withSign(sign: Int): Double = withSign(sign.toDouble())

@SinceKotlin("1.2")
public actual fun abs(x: Float): Float = if (x <= 0.0f) 0.0f - x else x

@SinceKotlin("1.2")
public actual fun sign(x: Float): Float = when {
    x.isNaN() -> Float.NaN
    x > 0.0f -> 1.0f
    x < 0.0f -> -1.0f
    else -> x
}

@SinceKotlin("1.2")
public actual fun min(a: Float, b: Float): Float = minOf(a, b)

@SinceKotlin("1.2")
public actual fun max(a: Float, b: Float): Float = maxOf(a, b)

@SinceKotlin("1.2")
public actual fun Float.pow(x: Float): Float = toDouble().pow(x.toDouble()).toFloat()

@SinceKotlin("1.2")
public actual fun Float.pow(n: Int): Float = toDouble().pow(n).toFloat()

@SinceKotlin("1.2")
public actual val Float.absoluteValue: Float get() = abs(this)

@SinceKotlin("1.2")
public actual val Float.sign: Float get() = sign(this)

@SinceKotlin("1.2")
public actual fun Float.withSign(sign: Float): Float = toDouble().withSign(sign.toDouble()).toFloat()

@SinceKotlin("1.2")
public actual fun Float.withSign(sign: Int): Float = toDouble().withSign(sign).toFloat()

@SinceKotlin("1.2")
public actual fun abs(n: Int): Int = if (n < 0) -n else n

@SinceKotlin("1.2")
public actual fun min(a: Int, b: Int): Int = if (a < b) a else b

@SinceKotlin("1.2")
public actual fun max(a: Int, b: Int): Int = if (a > b) a else b

@SinceKotlin("1.2")
public actual val Int.absoluteValue: Int get() = abs(this)

@SinceKotlin("1.2")
public actual val Int.sign: Int get() = (this shr (Int.SIZE_BITS - 1)) or (-this ushr (Int.SIZE_BITS - 1))

@SinceKotlin("1.2")
public actual fun abs(n: Long): Long = if (n < 0) -n else n

@SinceKotlin("1.2")
public actual fun min(a: Long, b: Long): Long = if (a <= b) a else b

@SinceKotlin("1.2")
public actual fun max(a: Long, b: Long): Long = if (a >= b) a else b

@SinceKotlin("1.2")
public actual val Long.absoluteValue: Long get() = abs(this)

@SinceKotlin("1.2")
public actual val Long.sign: Int get() = ((this shr (Long.SIZE_BITS - 1)) or (-this ushr (Long.SIZE_BITS - 1))).toInt()

// Lua 5.1 has no portable bit reinterpretation. Scale by powers of two
// until the significand is in [1, 2) or the spacing reaches the smallest positive Double.
private fun Double.spacing(towardsZero: Boolean): Double {
    var magnitude = abs(this)
    var step = 2.220446049250313E-16 // 2^-52
    while (magnitude >= 2.0) {
        magnitude *= 0.5
        step *= 2.0
    }
    while (magnitude < 1.0 && step > Double.MIN_VALUE) {
        magnitude *= 2.0
        step *= 0.5
    }
    // Immediately below a power of two the spacing halves, except at the subnormal boundary.
    return if (towardsZero && magnitude == 1.0 && step > Double.MIN_VALUE) step * 0.5 else step
}

@SinceKotlin("1.2")
public actual val Double.ulp: Double
    get() = when {
        !isFinite() -> abs(this)
        this == 0.0 -> Double.MIN_VALUE
        else -> spacing(false)
    }

@SinceKotlin("1.2")
public actual fun Double.nextDown(): Double = when {
    isNaN() || this == Double.NEGATIVE_INFINITY -> this
    this == Double.POSITIVE_INFINITY -> Double.MAX_VALUE
    this == 0.0 -> -Double.MIN_VALUE
    else -> this - spacing(this > 0.0)
}

@SinceKotlin("1.2")
public actual fun Double.nextUp(): Double = -(-this).nextDown()

@SinceKotlin("1.2")
public actual fun Double.nextTowards(to: Double): Double = when {
    isNaN() || to.isNaN() -> Double.NaN
    to == this -> to
    to > this -> nextUp()
    else -> nextDown()
}

@kotlin.lua.LuaQualifier("math")
@kotlin.lua.LuaName("floor")
private external fun nativeFloor(x: Double): Double

// Lua 5.3 can return an integer from math.floor. Retain floating arithmetic and signed zero.
@SinceKotlin("1.2")
public actual fun floor(x: Double): Double = if (x == 0.0) x else nativeFloor(x) * 1.0

@SinceKotlin("1.2")
public actual fun ceil(x: Double): Double = -floor(-x)

@SinceKotlin("1.2")
public actual fun truncate(x: Double): Double = if (x < 0) ceil(x) else floor(x)

// Rounding to a floating value breaks ties toward the even integer.
// Rounding to Int or Long breaks them toward positive infinity.
private fun roundToNearest(x: Double, tiesToEven: Boolean): Double {
    if (!x.isFinite() || x == 0.0) return x
    val lower = floor(x)
    val fraction = x - lower
    return if (fraction < 0.5 || (tiesToEven && fraction == 0.5 && lower % 2.0 == 0.0)) lower else ceil(x)
}

@SinceKotlin("1.2")
public actual fun round(x: Double): Double = roundToNearest(x, tiesToEven = true)

@SinceKotlin("1.2")
public actual fun Double.roundToInt(): Int {
    if (isNaN()) throw IllegalArgumentException("Cannot round NaN value.")
    return roundToNearest(this, tiesToEven = false).toInt()
}

@SinceKotlin("1.2")
public actual fun Double.roundToLong(): Long {
    if (isNaN()) throw IllegalArgumentException("Cannot round NaN value.")
    return roundToNearest(this, tiesToEven = false).toLong()
}

@SinceKotlin("1.2")
public actual fun floor(x: Float): Float = floor(x.toDouble()).toFloat()

@SinceKotlin("1.2")
public actual fun ceil(x: Float): Float = ceil(x.toDouble()).toFloat()

@SinceKotlin("1.2")
public actual fun truncate(x: Float): Float = truncate(x.toDouble()).toFloat()

@SinceKotlin("1.2")
public actual fun round(x: Float): Float = round(x.toDouble()).toFloat()

@SinceKotlin("1.2")
public actual fun Float.roundToInt(): Int = toDouble().roundToInt()

@SinceKotlin("1.2")
public actual fun Float.roundToLong(): Long = toDouble().roundToLong()
