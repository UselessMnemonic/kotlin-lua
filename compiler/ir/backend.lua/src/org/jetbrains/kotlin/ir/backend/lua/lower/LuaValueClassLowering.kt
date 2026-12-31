/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.lower

import org.jetbrains.kotlin.backend.common.FileLoweringPass
import org.jetbrains.kotlin.descriptors.ValueClassBackendAgnosticApi
import org.jetbrains.kotlin.ir.IrElement
import org.jetbrains.kotlin.ir.IrStatement
import org.jetbrains.kotlin.ir.declarations.*
import org.jetbrains.kotlin.ir.expressions.*
import org.jetbrains.kotlin.ir.symbols.IrValueSymbol
import org.jetbrains.kotlin.ir.symbols.UnsafeDuringIrConstructionAPI
import org.jetbrains.kotlin.ir.types.classOrNull
import org.jetbrains.kotlin.ir.util.companionObject
import org.jetbrains.kotlin.ir.util.constructedClass
import org.jetbrains.kotlin.ir.visitors.*

/** Keep a payload in its underlying representation when every use is a direct read.
 * Leave escaping values and observable initialization on the ordinary class path. */
@OptIn(UnsafeDuringIrConstructionAPI::class, ValueClassBackendAgnosticApi::class)
internal class LuaValueClassLowering : FileLoweringPass {
    private fun IrConstructorCall.payload(): IrExpression? {
        val constructor = symbol.owner
        val klass = constructor.constructedClass
        if (!klass.isValue || !constructor.isPrimary || klass.isFullValueClass || klass.typeParameters.isNotEmpty()) return null
        if (klass.companionObject() != null || klass.declarations.any { it is IrAnonymousInitializer || it is IrField }) return null
        return arguments.singleOrNull()?.takeIf { it.type == constructor.parameters.single().type }
    }

    private fun IrCall.payloadReceiver(): IrExpression? {
        val receiver = dispatchReceiver ?: return null
        val klass = receiver.type.classOrNull?.owner ?: return null
        if (!klass.isValue) return null
        val property = symbol.owner.correspondingPropertySymbol?.owner ?: return null
        if (property.parent != klass || property.getter != symbol.owner || property.backingField == null) return null
        val representation = klass.inlineClassRepresentation(treatCompatibleFullValueClassesAsInline = false)
        return receiver.takeIf { property.name == representation?.underlyingPropertyName }
    }

    override fun lower(irFile: IrFile) {
        val boxed = mutableSetOf<IrValueSymbol>()
        irFile.acceptChildrenVoid(object : IrVisitorVoid() {
            override fun visitElement(element: IrElement) = element.acceptChildrenVoid(this)

            override fun visitCall(expression: IrCall) {
                if (expression.payloadReceiver() !is IrGetValue) visitElement(expression)
            }

            override fun visitGetValue(expression: IrGetValue) {
                if (expression.type.classOrNull?.owner?.isValue == true) boxed += expression.symbol
            }
        })

        val unboxed = mutableSetOf<IrValueSymbol>()
        irFile.transformChildrenVoid(object : IrElementTransformerVoid() {
            override fun visitVariable(declaration: IrVariable): IrStatement {
                val call = declaration.initializer as? IrConstructorCall
                if (call != null && !declaration.isVar && declaration.symbol !in boxed && declaration.type == call.type) {
                    call.payload()?.let { payload ->
                        unboxed += declaration.symbol
                        declaration.type = payload.type
                        declaration.initializer = payload
                    }
                }
                return super.visitVariable(declaration)
            }

            override fun visitCall(expression: IrCall): IrExpression {
                val receiver = expression.payloadReceiver()
                if (receiver is IrGetValue && receiver.symbol in unboxed) {
                    receiver.type = expression.type
                    return receiver
                }
                if (receiver is IrConstructorCall) receiver.payload()?.let { return it.transform(this, null) }
                return super.visitCall(expression)
            }
        })
    }
}
