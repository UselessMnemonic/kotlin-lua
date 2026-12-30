/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.lua.internal

// All supported dialects have the ^ operator. Lua 5.3 makes math.pow optional.
internal external fun rawPow(base: Double, exponent: Double): Double
