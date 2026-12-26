/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua

import org.jetbrains.kotlin.ir.expressions.IrStatementOriginImpl

object LuaStatementOrigin {
    val ARRAY_INITIALIZATION: IrStatementOriginImpl by IrStatementOriginImpl
    val DYNAMIC_SPREAD: IrStatementOriginImpl by IrStatementOriginImpl
    val UNSIGNED_TO_DYNAMIC: IrStatementOriginImpl by IrStatementOriginImpl
    val BOX_UNSIGNED: IrStatementOriginImpl by IrStatementOriginImpl
    val UNBOX_UNSIGNED: IrStatementOriginImpl by IrStatementOriginImpl
}
