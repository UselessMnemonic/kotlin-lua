/*
 * Copyright 2010-2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.math

import kotlin.lua.LuaName
import kotlin.lua.LuaQualifier

@SinceKotlin("1.2")
@LuaQualifier("math")
public actual external fun sqrt(x: Double): Double

@SinceKotlin("1.2")
public actual fun hypot(x: Double, y: Double): Double {
    if (x.isInfinite() || y.isInfinite()) return Double.POSITIVE_INFINITY
    val a = abs(x)
    val b = abs(y)
    val scale = max(a, b)
    if (scale == 0.0) return 0.0
    // Scale by the larger operand so neither square can overflow.
    val ratio = min(a, b) / scale
    return scale * sqrt(1.0 + ratio * ratio)
}

@SinceKotlin("1.2")
@LuaQualifier("math")
public actual external fun exp(x: Double): Double

@SinceKotlin("1.2")
@LuaQualifier("math")
@LuaName("log")
public actual external fun ln(x: Double): Double

@SinceKotlin("1.2")
public actual fun log(x: Double, base: Double): Double =
    if (base <= 0.0 || base == 1.0) Double.NaN else ln(x) / ln(base)

@SinceKotlin("1.2")
public actual fun log10(x: Double): Double = ln(x) / ln(10.0)

@SinceKotlin("1.2")
public actual fun log2(x: Double): Double = ln(x) / ln(2.0)

// Lua has neither expm1 nor log1p. Near zero, compensate for rounding to
// a value near one by scaling with the ratio of the original and recovered x.
@SinceKotlin("1.2")
public actual fun expm1(x: Double): Double {
    val e = exp(x)
    if (e == 1.0) return x
    if (e < 0.5 || e > 2.0) return e - 1.0
    return (e - 1.0) * (x / ln(e))
}

@SinceKotlin("1.2")
public actual fun ln1p(x: Double): Double {
    val sum = 1.0 + x
    if (sum == 1.0) return x
    if (sum < 0.5 || sum > 2.0) return ln(sum)
    return ln(sum) * (x / (sum - 1.0))
}

@SinceKotlin("1.2")
public actual fun hypot(x: Float, y: Float): Float = hypot(x.toDouble(), y.toDouble()).toFloat()

@SinceKotlin("1.2")
public actual fun sqrt(x: Float): Float = sqrt(x.toDouble()).toFloat()

@SinceKotlin("1.2")
public actual fun exp(x: Float): Float = exp(x.toDouble()).toFloat()

@SinceKotlin("1.2")
public actual fun expm1(x: Float): Float = expm1(x.toDouble()).toFloat()

@SinceKotlin("1.2")
public actual fun log(x: Float, base: Float): Float = log(x.toDouble(), base.toDouble()).toFloat()

@SinceKotlin("1.2")
public actual fun ln(x: Float): Float = ln(x.toDouble()).toFloat()

@SinceKotlin("1.2")
public actual fun log10(x: Float): Float = log10(x.toDouble()).toFloat()

@SinceKotlin("1.2")
public actual fun log2(x: Float): Float = log2(x.toDouble()).toFloat()

@SinceKotlin("1.2")
public actual fun ln1p(x: Float): Float = ln1p(x.toDouble()).toFloat()

@SinceKotlin("1.8")
public actual fun cbrt(x: Double): Double {
    if (!x.isFinite() || x == 0.0) return x
    val a = abs(x)
    val t = a.pow(1.0 / 3.0)
    // Refine the estimate as in Kotlin/Wasm's fdlibm cube root. Dividing
    // by t² avoids forming t³ at either extreme of the floating-point range.
    val r = a / (t * t)
    return (t + t * ((r - t) / (2.0 * t + r))).withSign(x)
}

@SinceKotlin("1.8")
public actual fun cbrt(x: Float): Float = cbrt(x.toDouble()).toFloat()
