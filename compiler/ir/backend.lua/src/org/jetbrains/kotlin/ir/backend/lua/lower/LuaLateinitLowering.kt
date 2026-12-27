/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.lower

import org.jetbrains.kotlin.backend.common.lower.LateinitLowering
import org.jetbrains.kotlin.backend.common.lower.UninitializedPropertyAccessExceptionThrower
import org.jetbrains.kotlin.ir.IrStatement
import org.jetbrains.kotlin.ir.backend.lua.LuaBackendContext
import org.jetbrains.kotlin.ir.declarations.IrProperty

internal class LuaLateinitLowering(context: LuaBackendContext) :
    LateinitLowering(context, UninitializedPropertyAccessExceptionThrower(context.linkedSymbols)) {
    override fun visitProperty(declaration: IrProperty): IrStatement {
        // A preceding ::property.isInitialized may already have made the field nullable.
        // Start from the declared type so the common pass still generates the checked getter.
        if (declaration.isLateinit && !declaration.isFakeOverride) {
            declaration.backingField!!.type = declaration.getter!!.returnType
        }
        return super.visitProperty(declaration)
    }
}
