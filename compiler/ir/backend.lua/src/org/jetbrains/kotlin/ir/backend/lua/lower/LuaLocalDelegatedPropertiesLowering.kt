/*
 * Copyright 2010-2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.lower

import org.jetbrains.kotlin.backend.common.BodyLoweringPass
import org.jetbrains.kotlin.backend.common.LoweringContext
import org.jetbrains.kotlin.ir.IrStatement
import org.jetbrains.kotlin.ir.declarations.IrDeclaration
import org.jetbrains.kotlin.ir.declarations.IrLocalDelegatedProperty
import org.jetbrains.kotlin.ir.expressions.IrBody
import org.jetbrains.kotlin.ir.expressions.impl.IrCompositeImpl
import org.jetbrains.kotlin.ir.visitors.IrElementTransformerVoid
import org.jetbrains.kotlin.ir.visitors.transformChildrenVoid

// Like LocalDelegatedPropertiesLowering, expose accessors before lifting local declarations.
// The common pass requires CommonBackendContext, while Lua provides LoweringContext.
internal class LuaLocalDelegatedPropertiesLowering(private val context: LoweringContext) : IrElementTransformerVoid(), BodyLoweringPass {
    override fun lower(irBody: IrBody, container: IrDeclaration) {
        irBody.accept(this, null)
    }

    override fun visitLocalDelegatedProperty(declaration: IrLocalDelegatedProperty): IrStatement {
        declaration.transformChildrenVoid(this)
        return IrCompositeImpl(declaration.startOffset, declaration.endOffset, context.irBuiltIns.unitType).apply {
            statements.add(declaration.getter)
            declaration.setter?.let(statements::add)
            declaration.delegate?.let(statements::add)
        }
    }
}
