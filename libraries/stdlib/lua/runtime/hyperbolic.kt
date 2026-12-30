/*
 * Copyright 2010-2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.math

// As in Kotlin/JS's math polyfills, use the cubic terms near zero and
// the leading logarithm at large magnitudes to avoid loss of precision.
private const val SMALL = 0.0001220703125 // 2^-13
private const val LARGE = 67108864.0 // 2^26

// The half-exponential still fits for a short interval after exp(x) overflows.
private fun halfExp(x: Double): Double {
    val root = exp(x * 0.5)
    return (root * 0.5) * root
}

@SinceKotlin("1.2")
public actual fun sinh(x: Double): Double {
    val a = abs(x)
    if (a < SMALL) return if (x == 0.0) x else x + x * x * x / 6.0
    if (a > 22.0) return halfExp(a).withSign(x)
    val t = expm1(a)
    return (0.5 * (t + t / (1.0 + t))).withSign(x)
}

@SinceKotlin("1.2")
public actual fun cosh(x: Double): Double {
    val a = abs(x)
    if (a > 22.0) return halfExp(a)
    val e = exp(a)
    return (e + 1.0 / e) * 0.5
}

@SinceKotlin("1.2")
public actual fun tanh(x: Double): Double {
    val t = expm1(-2.0 * abs(x))
    return (-t / (2.0 + t)).withSign(x)
}

@SinceKotlin("1.2")
public actual fun asinh(x: Double): Double {
    val a = abs(x)
    if (a < SMALL) return if (x == 0.0) x else x - x * x * x / 6.0
    if (a > LARGE) return (ln(a) + ln(2.0)).withSign(x)
    return ln1p(a + a * a / (1.0 + sqrt(1.0 + a * a))).withSign(x)
}

@SinceKotlin("1.2")
public actual fun acosh(x: Double): Double {
    if (x < 1.0) return Double.NaN
    if (x > LARGE) return ln(x) + ln(2.0)
    val t = x - 1.0
    return ln1p(t + sqrt(t * (x + 1.0)))
}

@SinceKotlin("1.2")
public actual fun atanh(x: Double): Double {
    val a = abs(x)
    if (a > 1.0) return Double.NaN
    return (0.5 * ln1p(2.0 * a / (1.0 - a))).withSign(x)
}

@SinceKotlin("1.2")
public actual fun sinh(x: Float): Float = sinh(x.toDouble()).toFloat()

@SinceKotlin("1.2")
public actual fun cosh(x: Float): Float = cosh(x.toDouble()).toFloat()

@SinceKotlin("1.2")
public actual fun tanh(x: Float): Float = tanh(x.toDouble()).toFloat()

@SinceKotlin("1.2")
public actual fun asinh(x: Float): Float = asinh(x.toDouble()).toFloat()

@SinceKotlin("1.2")
public actual fun acosh(x: Float): Float = acosh(x.toDouble()).toFloat()

@SinceKotlin("1.2")
public actual fun atanh(x: Float): Float = atanh(x.toDouble()).toFloat()
