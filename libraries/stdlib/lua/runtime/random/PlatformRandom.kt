/*
 * Copyright 2010-2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.random

import kotlin.lua.LuaQualifier

@LuaQualifier("math")
private external fun random(): Double

internal actual val defaultRandom: Random = Random((random() * 4294967296.0).toLong().toInt())

private const val INV_2_26: Double = 1.0 / 67108864.0
private const val INV_2_53: Double = 1.0 / 9007199254740992.0

internal actual fun doubleFromParts(hi26: Int, low27: Int): Double =
    hi26 * INV_2_26 + low27 * INV_2_53
