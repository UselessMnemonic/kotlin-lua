/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.lua.internal

// FIR owns kotlin.Unit as an intrinsic. Use ordinary Kotlin object dispatch
// when a caller needs the value of a Unit expression.
@PublishedApi
internal object UnitValue {
    override fun toString(): String = "kotlin.Unit"
}

@PublishedApi
internal fun unitValue(): UnitValue = UnitValue
