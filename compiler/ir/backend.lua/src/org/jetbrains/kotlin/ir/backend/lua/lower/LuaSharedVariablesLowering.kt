/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.lower

import org.jetbrains.kotlin.backend.common.LoweringContext
import org.jetbrains.kotlin.backend.common.lower.SharedVariablesLowering
import org.jetbrains.kotlin.descriptors.DescriptorVisibilities
import org.jetbrains.kotlin.ir.IrElement
import org.jetbrains.kotlin.ir.declarations.IrClass
import org.jetbrains.kotlin.ir.declarations.IrDeclaration
import org.jetbrains.kotlin.ir.declarations.IrSimpleFunction
import org.jetbrains.kotlin.ir.expressions.IrBody
import org.jetbrains.kotlin.ir.expressions.IrRichFunctionReference
import org.jetbrains.kotlin.ir.expressions.IrRichPropertyReference
import org.jetbrains.kotlin.ir.visitors.IrVisitorVoid
import org.jetbrains.kotlin.ir.visitors.acceptChildrenVoid
import org.jetbrains.kotlin.ir.visitors.acceptVoid

/** Native Lua upvalues suffice until a lifted declaration needs to capture the same mutable storage. */
internal class LuaSharedVariablesLowering(context: LoweringContext) : SharedVariablesLowering(context) {
    override fun lower(irBody: IrBody, container: IrDeclaration) {
        var hasLiftedDeclaration = false
        irBody.acceptChildrenVoid(object : IrVisitorVoid() {
            override fun visitElement(element: IrElement) {
                if (!hasLiftedDeclaration) element.acceptChildrenVoid(this)
            }

            // Match LocalDeclarationsLowering: callable adapters stay in their enclosing scope.
            override fun visitRichFunctionReference(expression: IrRichFunctionReference) {
                expression.boundValues.forEach { it.acceptVoid(this) }
                expression.invokeFunction.acceptChildrenVoid(this)
            }

            override fun visitRichPropertyReference(expression: IrRichPropertyReference) {
                expression.boundValues.forEach { it.acceptVoid(this) }
                expression.getterFunction.acceptChildrenVoid(this)
                expression.setterFunction?.acceptChildrenVoid(this)
            }

            override fun visitSimpleFunction(declaration: IrSimpleFunction) {
                if (declaration.visibility == DescriptorVisibilities.LOCAL && !declaration.name.isSpecial) {
                    hasLiftedDeclaration = true
                } else {
                    super.visitSimpleFunction(declaration)
                }
            }

            override fun visitClass(declaration: IrClass) {
                hasLiftedDeclaration = true
            }
        })
        if (hasLiftedDeclaration) super.lower(irBody, container)
    }
}
