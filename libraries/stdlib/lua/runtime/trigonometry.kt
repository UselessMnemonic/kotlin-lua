/*
 * Copyright 2010-2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.math

import kotlin.lua.LuaName
import kotlin.lua.LuaQualifier

@SinceKotlin("1.2")
@LuaQualifier("math")
public actual external fun sin(x: Double): Double

@SinceKotlin("1.2")
@LuaQualifier("math")
public actual external fun cos(x: Double): Double

@SinceKotlin("1.2")
@LuaQualifier("math")
public actual external fun tan(x: Double): Double

@SinceKotlin("1.2")
@LuaQualifier("math")
public actual external fun asin(x: Double): Double

@SinceKotlin("1.2")
@LuaQualifier("math")
public actual external fun acos(x: Double): Double

@SinceKotlin("1.2")
@LuaQualifier("math")
public actual external fun atan(x: Double): Double

// Lua 5.3 moved the two-argument arctangent from math.atan2 to math.atan.
@LuaQualifier("math")
@LuaName("atan2")
private external val nativeAtan2: ((Double, Double) -> Double)?

@LuaQualifier("math")
@LuaName("atan")
private external fun atan(y: Double, x: Double): Double

@SinceKotlin("1.2")
public actual fun atan2(y: Double, x: Double): Double {
    val atan2 = nativeAtan2
    return if (atan2 != null) atan2(y, x) else atan(y, x)
}

@SinceKotlin("1.2")
public actual fun sin(x: Float): Float = sin(x.toDouble()).toFloat()

@SinceKotlin("1.2")
public actual fun cos(x: Float): Float = cos(x.toDouble()).toFloat()

@SinceKotlin("1.2")
public actual fun tan(x: Float): Float = tan(x.toDouble()).toFloat()

@SinceKotlin("1.2")
public actual fun asin(x: Float): Float = asin(x.toDouble()).toFloat()

@SinceKotlin("1.2")
public actual fun acos(x: Float): Float = acos(x.toDouble()).toFloat()

@SinceKotlin("1.2")
public actual fun atan(x: Float): Float = atan(x.toDouble()).toFloat()

@SinceKotlin("1.2")
public actual fun atan2(y: Float, x: Float): Float = atan2(y.toDouble(), x.toDouble()).toFloat()
