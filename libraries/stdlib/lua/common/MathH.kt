/*
 * Copyright 2010-2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.math

// Subset of common/src/kotlin/MathH.kt implemented by the Lua standard library.

/**
 * Ratio of the circumference of a circle to its _diameter_, approximately 3.14159.
 *
 * @see TAU
 */
@SinceKotlin("1.2")
public const val PI: Double = 3.141592653589793

/**
 * Ratio of the circumference of a circle to its _radius_, equals 2 times [PI] or approximately 6.28319.
 *
 * Tau (τ) radians is a full circle, making it easy to express fractions of a circle as τ/n.
 *
 * @see PI
 */
@SinceKotlin("2.5")
public const val TAU: Double = 2 * PI

/** Base of the natural logarithms, approximately 2.71828. */
@SinceKotlin("1.2")
public const val E: Double = 2.718281828459045

/**
 * Returns the absolute value of the given value [x].
 *
 * Special cases:
 *   - `abs(NaN)` is `NaN`
 *
 * @see absoluteValue extension property for [Double]
 * @sample samples.math.MathSamples.Doubles.abs
 */
@SinceKotlin("1.2")
public expect fun abs(x: Double): Double

/**
 * Returns the sign of the given value [x]:
 *   - `-1.0` if the value is negative,
 *   - zero if the value is zero,
 *   - `1.0` if the value is positive
 *
 * Special cases:
 *   - `sign(NaN)` is `NaN`
 *   - `sign(-0.0)` is `-0.0`
 *
 * @sample samples.math.MathSamples.Doubles.signFun
 */
@SinceKotlin("1.2")
public expect fun sign(x: Double): Double

/**
 * Returns the smaller of two values.
 *
 * If either value is `NaN`, then the result is `NaN`.
 *
 * @sample samples.math.MathSamples.Doubles.min
 */
@SinceKotlin("1.2")
public expect fun min(a: Double, b: Double): Double

/**
 * Returns the greater of two values.
 *
 * If either value is `NaN`, then the result is `NaN`.
 *
 * @sample samples.math.MathSamples.Doubles.max
 */
@SinceKotlin("1.2")
public expect fun max(a: Double, b: Double): Double

/**
 * Raises this value to the power [x].
 *
 * Special cases:
 *   - `b.pow(0.0)` is `1.0`
 *   - `b.pow(1.0) == b`
 *   - `b.pow(NaN)` is `NaN`
 *   - `NaN.pow(x)` is `NaN` for `x != 0.0`
 *   - `b.pow(Inf)` is `NaN` for `abs(b) == 1.0`
 *   - `b.pow(x)` is `NaN` for `b < 0` and `x` is finite and not an integer
 *
 * @sample samples.math.MathSamples.Doubles.powDouble
 */
@SinceKotlin("1.2")
public expect fun Double.pow(x: Double): Double

/**
 * Raises this value to the integer power [n].
 *
 * See the other overload of [pow] for details.
 *
 * @sample samples.math.MathSamples.Doubles.powInt
 */
@SinceKotlin("1.2")
public expect fun Double.pow(n: Int): Double

/**
 * Returns the absolute value of this value.
 *
 * Special cases:
 *   - `NaN.absoluteValue` is `NaN`
 *
 * @see abs function
 * @sample samples.math.MathSamples.Doubles.absoluteValue
 */
@SinceKotlin("1.2")
public expect val Double.absoluteValue: Double

/**
 * Returns the sign of this value:
 *   - `-1.0` if the value is negative,
 *   - zero if the value is zero,
 *   - `1.0` if the value is positive
 *
 * Special cases:
 *   - `NaN.sign` is `NaN`
 *   - `(-0.0).sign` is `-0.0`
 *
 * @sample samples.math.MathSamples.Doubles.sign
 */
@SinceKotlin("1.2")
public expect val Double.sign: Double

/**
 * Returns this value with the sign bit same as of the [sign] value.
 *
 * If [sign] is `NaN` the sign of the result is undefined.
 *
 * @sample samples.math.MathSamples.Doubles.withSignDouble
 */
@SinceKotlin("1.2")
public expect fun Double.withSign(sign: Double): Double

/**
 * Returns this value with the sign bit same as of the [sign] value.
 *
 * @sample samples.math.MathSamples.Doubles.withSignInt
 */
@SinceKotlin("1.2")
public expect fun Double.withSign(sign: Int): Double

/**
 * Returns the absolute value of the given value [x].
 *
 * Special cases:
 *   - `abs(NaN)` is `NaN`
 *
 * @see absoluteValue extension property for [Float]
 * @sample samples.math.MathSamples.Floats.absoluteValue
 */
@SinceKotlin("1.2")
public expect fun abs(x: Float): Float

/**
 * Returns the sign of the given value [x]:
 *   - `-1.0` if the value is negative,
 *   - zero if the value is zero,
 *   - `1.0` if the value is positive
 *
 * Special cases:
 *   - `sign(NaN)` is `NaN`
 *   - `sign(-0.0)` is `-0.0`
 *
 * @sample samples.math.MathSamples.Floats.signFun
 */
@SinceKotlin("1.2")
public expect fun sign(x: Float): Float

/**
 * Returns the smaller of two values.
 *
 * If either value is `NaN`, then the result is `NaN`.
 *
 * @sample samples.math.MathSamples.Floats.min
 */
@SinceKotlin("1.2")
public expect fun min(a: Float, b: Float): Float

/**
 * Returns the greater of two values.
 *
 * If either value is `NaN`, then the result is `NaN`.
 *
 * @sample samples.math.MathSamples.Floats.max
 */
@SinceKotlin("1.2")
public expect fun max(a: Float, b: Float): Float

/**
 * Raises this value to the power [x].
 *
 * Special cases:
 *   - `b.pow(0.0)` is `1.0`
 *   - `b.pow(1.0) == b`
 *   - `b.pow(NaN)` is `NaN`
 *   - `NaN.pow(x)` is `NaN` for `x != 0.0`
 *   - `b.pow(Inf)` is `NaN` for `abs(b) == 1.0`
 *   - `b.pow(x)` is `NaN` for `b < 0` and `x` is finite and not an integer
 *
 * @sample samples.math.MathSamples.Floats.powFloat
 */
@SinceKotlin("1.2")
public expect fun Float.pow(x: Float): Float

/**
 * Raises this value to the integer power [n].
 *
 * See the other overload of [pow] for details.
 *
 * @sample samples.math.MathSamples.Floats.powInt
 */
@SinceKotlin("1.2")
public expect fun Float.pow(n: Int): Float

/**
 * Returns the absolute value of this value.
 *
 * Special cases:
 *   - `NaN.absoluteValue` is `NaN`
 *
 * @see abs function
 * @sample samples.math.MathSamples.Floats.absoluteValue
 */
@SinceKotlin("1.2")
public expect val Float.absoluteValue: Float

/**
 * Returns the sign of this value:
 *   - `-1.0` if the value is negative,
 *   - zero if the value is zero,
 *   - `1.0` if the value is positive
 *
 * Special cases:
 *   - `NaN.sign` is `NaN`
 *   - `(-0.0).sign` is `-0.0`
 *
 * @sample samples.math.MathSamples.Floats.sign
 */
@SinceKotlin("1.2")
public expect val Float.sign: Float

/**
 * Returns this value with the sign bit same as of the [sign] value.
 *
 * If [sign] is `NaN` the sign of the result is undefined.
 *
 * @sample samples.math.MathSamples.Floats.withSignFloat
 */
@SinceKotlin("1.2")
public expect fun Float.withSign(sign: Float): Float

/**
 * Returns this value with the sign bit same as of the [sign] value.
 *
 * @sample samples.math.MathSamples.Floats.withSignInt
 */
@SinceKotlin("1.2")
public expect fun Float.withSign(sign: Int): Float

/**
 * Returns the absolute value of the given value [n].
 *
 * Special cases:
 *   - `abs(Int.MIN_VALUE)` is `Int.MIN_VALUE` due to an overflow
 *
 * @see absoluteValue extension property for [Int]
 * @sample samples.math.MathSamples.Ints.abs
 */
@SinceKotlin("1.2")
public expect fun abs(n: Int): Int

/**
 * Returns the smaller of two values.
 *
 * @sample samples.math.MathSamples.Ints.min
 */
@SinceKotlin("1.2")
public expect fun min(a: Int, b: Int): Int

/**
 * Returns the greater of two values.
 *
 * @sample samples.math.MathSamples.Ints.max
 */
@SinceKotlin("1.2")
public expect fun max(a: Int, b: Int): Int

/**
 * Returns the absolute value of this value.
 *
 * Special cases:
 *   - `Int.MIN_VALUE.absoluteValue` is `Int.MIN_VALUE` due to an overflow
 *
 * @see abs function
 * @sample samples.math.MathSamples.Ints.absoluteValue
 */
@SinceKotlin("1.2")
public expect val Int.absoluteValue: Int

/**
 * Returns the sign of this value:
 *   - `-1` if the value is negative,
 *   - `0` if the value is zero,
 *   - `1` if the value is positive
 *
 * @sample samples.math.MathSamples.Ints.sign
 */
@SinceKotlin("1.2")
public expect val Int.sign: Int

/**
 * Returns the absolute value of the given value [n].
 *
 * Special cases:
 *   - `abs(Long.MIN_VALUE)` is `Long.MIN_VALUE` due to an overflow
 *
 * @see absoluteValue extension property for [Long]
 * @sample samples.math.MathSamples.Longs.abs
 */
@SinceKotlin("1.2")
public expect fun abs(n: Long): Long

/**
 * Returns the smaller of two values.
 *
 * @sample samples.math.MathSamples.Longs.min
 */
@SinceKotlin("1.2")
public expect fun min(a: Long, b: Long): Long

/**
 * Returns the greater of two values.
 *
 * @sample samples.math.MathSamples.Longs.max
 */
@SinceKotlin("1.2")
public expect fun max(a: Long, b: Long): Long

/**
 * Returns the absolute value of this value.
 *
 * Special cases:
 *   - `Long.MIN_VALUE.absoluteValue` is `Long.MIN_VALUE` due to an overflow
 *
 * @see abs function
 * @sample samples.math.MathSamples.Longs.absoluteValue
 */
@SinceKotlin("1.2")
public expect val Long.absoluteValue: Long

/**
 * Returns the sign of this value:
 *   - `-1` if the value is negative,
 *   - `0` if the value is zero,
 *   - `1` if the value is positive
 *
 * @sample samples.math.MathSamples.Longs.sign
 */
@SinceKotlin("1.2")
public expect val Long.sign: Int

/**
 * Returns the ulp (unit in the last place) of this value.
 *
 * An ulp is a positive distance between this value and the next nearest [Double] value larger in magnitude.
 *
 * Special cases:
 *   - `NaN.ulp` is `NaN`
 *   - `x.ulp` is `+Inf` when `x` is `+Inf` or `-Inf`
 *   - `x.ulp` is `2^971` when `x` is `Double.MAX_VALUE` or `-Double.MAX_VALUE`
 *   - `0.0.ulp` is `Double.MIN_VALUE`
 *
 * @see nextUp
 * @see nextDown
 * @see nextTowards
 * @sample samples.math.MathSamples.Doubles.ulp
 * @sample samples.math.MathSamples.Doubles.discreteValues
 */
@SinceKotlin("1.2")
public expect val Double.ulp: Double

/**
 * Returns the [Double] value nearest to this value in a direction of positive infinity.
 *
 * Special cases:
 *   - `NaN.nextUp()` is `NaN`
 *   - `Double.POSITIVE_INFINITY.nextUp()` is `+Infinity`
 *   - `0.0.nextUp()` is `Double.MIN_VALUE`
 *
 * @see nextTowards
 * @see nextDown
 * @see ulp
 * @sample samples.math.MathSamples.Doubles.nextUp
 * @sample samples.math.MathSamples.Doubles.discreteValues
 */
@SinceKotlin("1.2")
public expect fun Double.nextUp(): Double

/**
 * Returns the [Double] value nearest to this value in a direction of negative infinity.
 *
 * Special cases:
 *   - `NaN.nextDown()` is `NaN`
 *   - `Double.NEGATIVE_INFINITY.nextDown()` is `-Infinity`
 *   - `0.0.nextDown()` is `-Double.MIN_VALUE`
 *
 * @see nextUp
 * @see nextTowards
 * @see ulp
 * @sample samples.math.MathSamples.Doubles.nextDown
 * @sample samples.math.MathSamples.Doubles.discreteValues
 */
@SinceKotlin("1.2")
public expect fun Double.nextDown(): Double

/**
 * Returns the [Double] value nearest to this value in a direction from this value towards the value [to].
 *
 * Special cases:
 *   - `x.nextTowards(y)` is `NaN` if either `x` or `y` are `NaN`
 *   - `x.nextTowards(x) == x`
 *
 * @see nextUp
 * @see nextDown
 * @see ulp
 * @sample samples.math.MathSamples.Doubles.nextTowards
 * @sample samples.math.MathSamples.Doubles.discreteValues
 */
@SinceKotlin("1.2")
public expect fun Double.nextTowards(to: Double): Double

/**
 * Rounds the given value [x] to an integer towards positive infinity.
 *
 * Special cases:
 *   - `ceil(x)` is `x` where `x` is `NaN` or `+Inf` or `-Inf` or already a mathematical integer.
 *
 * @return the smallest double value that is greater than or equal to the given value [x] and is a mathematical integer.
 *
 * @sample samples.math.MathSamples.Doubles.ceil
 * @sample samples.math.MathSamples.Doubles.roundingModes
 */
@SinceKotlin("1.2")
public expect fun ceil(x: Double): Double

/**
 * Rounds the given value [x] to an integer towards negative infinity.
 *
 * Special cases:
 *   - `floor(x)` is `x` where `x` is `NaN` or `+Inf` or `-Inf` or already a mathematical integer.
 *
 * @return the largest double value that is smaller than or equal to the given value [x] and is a mathematical integer.
 *
 * @sample samples.math.MathSamples.Doubles.floor
 * @sample samples.math.MathSamples.Doubles.roundingModes
 */
@SinceKotlin("1.2")
public expect fun floor(x: Double): Double

/**
 * Rounds the given value [x] to an integer towards zero.
 *
 * Special cases:
 *   - `truncate(x)` is `x` where `x` is `NaN` or `+Inf` or `-Inf` or already a mathematical integer.
 *
 * @return the value [x] having its fractional part truncated.
 *
 * @sample samples.math.MathSamples.Doubles.truncate
 * @sample samples.math.MathSamples.Doubles.roundingModes
 */
@SinceKotlin("1.2")
public expect fun truncate(x: Double): Double

/**
 * Rounds the given value [x] towards the closest integer with ties rounded towards even integer.
 *
 * Special cases:
 *   - `round(x)` is `x` where `x` is `NaN` or `+Inf` or `-Inf` or already a mathematical integer.
 *
 * @sample samples.math.MathSamples.Doubles.round
 * @sample samples.math.MathSamples.Doubles.roundingModes
 */
@SinceKotlin("1.2")
public expect fun round(x: Double): Double

/**
 * Rounds this [Double] value to the nearest integer and converts the result to [Int].
 * Ties are rounded towards positive infinity.
 *
 * Special cases:
 *   - `x.roundToInt() == Int.MAX_VALUE` when `x > Int.MAX_VALUE`
 *   - `x.roundToInt() == Int.MIN_VALUE` when `x < Int.MIN_VALUE`
 *
 * @throws IllegalArgumentException when this value is `NaN`
 * @sample samples.math.MathSamples.Doubles.roundToInt
 */
@SinceKotlin("1.2")
public expect fun Double.roundToInt(): Int

/**
 * Rounds this [Double] value to the nearest integer and converts the result to [Long].
 * Ties are rounded towards positive infinity.
 *
 * Special cases:
 *   - `x.roundToLong() == Long.MAX_VALUE` when `x > Long.MAX_VALUE`
 *   - `x.roundToLong() == Long.MIN_VALUE` when `x < Long.MIN_VALUE`
 *
 * @throws IllegalArgumentException when this value is `NaN`
 * @sample samples.math.MathSamples.Doubles.roundToLong
 */
@SinceKotlin("1.2")
public expect fun Double.roundToLong(): Long

/**
 * Rounds the given value [x] to an integer towards positive infinity.
 *
 * Special cases:
 *   - `ceil(x)` is `x` where `x` is `NaN` or `+Inf` or `-Inf` or already a mathematical integer.
 *
 * @return the smallest Float value that is greater than or equal to the given value [x] and is a mathematical integer.
 *
 * @sample samples.math.MathSamples.Floats.ceil
 * @sample samples.math.MathSamples.Floats.roundingModes
 */
@SinceKotlin("1.2")
public expect fun ceil(x: Float): Float

/**
 * Rounds the given value [x] to an integer towards negative infinity.
 *
 * Special cases:
 *   - `floor(x)` is `x` where `x` is `NaN` or `+Inf` or `-Inf` or already a mathematical integer.
 *
 * @return the largest Float value that is smaller than or equal to the given value [x] and is a mathematical integer.
 *
 * @sample samples.math.MathSamples.Floats.floor
 * @sample samples.math.MathSamples.Floats.roundingModes
 */
@SinceKotlin("1.2")
public expect fun floor(x: Float): Float

/**
 * Rounds the given value [x] to an integer towards zero.
 *
 * Special cases:
 *   - `truncate(x)` is `x` where `x` is `NaN` or `+Inf` or `-Inf` or already a mathematical integer.
 *
 * @return the value [x] having its fractional part truncated.
 *
 * @sample samples.math.MathSamples.Floats.truncate
 * @sample samples.math.MathSamples.Floats.roundingModes
 */
@SinceKotlin("1.2")
public expect fun truncate(x: Float): Float

/**
 * Rounds the given value [x] towards the closest integer with ties rounded towards even integer.
 *
 * Special cases:
 *   - `round(x)` is `x` where `x` is `NaN` or `+Inf` or `-Inf` or already a mathematical integer.
 *
 * @sample samples.math.MathSamples.Floats.round
 * @sample samples.math.MathSamples.Floats.roundingModes
 */
@SinceKotlin("1.2")
public expect fun round(x: Float): Float

/**
 * Rounds this [Float] value to the nearest integer and converts the result to [Int].
 * Ties are rounded towards positive infinity.
 *
 * Special cases:
 *   - `x.roundToInt() == Int.MAX_VALUE` when `x > Int.MAX_VALUE`
 *   - `x.roundToInt() == Int.MIN_VALUE` when `x < Int.MIN_VALUE`
 *
 * @throws IllegalArgumentException when this value is `NaN`
 * @sample samples.math.MathSamples.Floats.roundToInt
 */
@SinceKotlin("1.2")
public expect fun Float.roundToInt(): Int

/**
 * Rounds this [Float] value to the nearest integer and converts the result to [Long].
 * Ties are rounded towards positive infinity.
 *
 * Special cases:
 *   - `x.roundToLong() == Long.MAX_VALUE` when `x > Long.MAX_VALUE`
 *   - `x.roundToLong() == Long.MIN_VALUE` when `x < Long.MIN_VALUE`
 *
 * @throws IllegalArgumentException when this value is `NaN`
 * @sample samples.math.MathSamples.Floats.roundToLong
 */
@SinceKotlin("1.2")
public expect fun Float.roundToLong(): Long
