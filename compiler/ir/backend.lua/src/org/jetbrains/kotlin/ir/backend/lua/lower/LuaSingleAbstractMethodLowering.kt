/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.lower

import org.jetbrains.kotlin.backend.common.FileLoweringPass
import org.jetbrains.kotlin.backend.common.IrElementTransformerVoidWithContext
import org.jetbrains.kotlin.backend.common.LoweringContext
import org.jetbrains.kotlin.backend.common.lower.MethodsFromAnyGeneratorForLowerings
import org.jetbrains.kotlin.backend.common.lower.createIrBuilder
import org.jetbrains.kotlin.descriptors.DescriptorVisibilities
import org.jetbrains.kotlin.descriptors.Modality
import org.jetbrains.kotlin.ir.builders.*
import org.jetbrains.kotlin.ir.builders.declarations.*
import org.jetbrains.kotlin.ir.declarations.*
import org.jetbrains.kotlin.ir.expressions.IrExpression
import org.jetbrains.kotlin.ir.expressions.IrTypeOperator
import org.jetbrains.kotlin.ir.expressions.IrTypeOperatorCall
import org.jetbrains.kotlin.ir.expressions.impl.IrInstanceInitializerCallImpl
import org.jetbrains.kotlin.ir.symbols.UnsafeDuringIrConstructionAPI
import org.jetbrains.kotlin.ir.types.IrTypeSystemContextImpl
import org.jetbrains.kotlin.ir.types.classOrFail
import org.jetbrains.kotlin.ir.util.*
import org.jetbrains.kotlin.name.Name
import org.jetbrains.kotlin.util.OperatorNameConventions

/**
 * Adapted from SingleAbstractMethodLowering. Lua links all modules before lowering, so every
 * conversion to the same interface can share one wrapper, including its delegate equality check.
 */
@OptIn(UnsafeDuringIrConstructionAPI::class)
internal class LuaSingleAbstractMethodLowering(private val context: LoweringContext) :
    FileLoweringPass, IrElementTransformerVoidWithContext() {
    private val wrappers = mutableMapOf<IrClass, IrClass>()
    private val typeSystem = IrTypeSystemContextImpl(context.irBuiltIns)

    override fun lower(irFile: IrFile) {
        irFile.transform(this, null)
        irFile.declarations += pendingWrappers
        pendingWrappers.clear()
    }

    private val pendingWrappers = mutableListOf<IrClass>()

    override fun visitTypeOperator(expression: IrTypeOperatorCall): IrExpression {
        if (expression.operator != IrTypeOperator.SAM_CONVERSION) return super.visitTypeOperator(expression)

        val invokable = expression.argument.transform(this, null)
        if (invokable.isNullConst()) return invokable
        val sam = expression.typeOperand.classOrFail.owner
        val wrapper = wrappers.getOrPut(sam) {
            createWrapper(sam, expression).also { pendingWrappers += it }
        }
        return context.createIrBuilder(currentScope!!.scope.scopeOwnerSymbol, expression.startOffset, expression.endOffset).run {
            fun wrap(value: IrExpression) = irCall(wrapper.constructors.single()).apply { arguments[0] = value }
            if (expression.typeOperand.isNullable() && invokable.type.isNullable()) {
                irBlock(resultType = expression.type) {
                    val tmp = irTemporary(invokable)
                    +irIfNull(expression.type, irGet(tmp), irNull(), wrap(irGet(tmp)))
                }
            } else wrap(invokable)
        }
    }

    private fun createWrapper(superClass: IrClass, createFor: IrTypeOperatorCall): IrClass {
        val superMethod = superClass.functions.single { it.modality == Modality.ABSTRACT }
        val wrappedFunctionClass =
            if (superMethod.isSuspend)
                context.irBuiltIns.suspendFunctionN(superMethod.nonDispatchParameters.size)
            else
                context.irBuiltIns.functionN(superMethod.nonDispatchParameters.size)
        val wrappedFunctionType = wrappedFunctionClass.defaultType

        val subclass = context.irFactory.buildClass {
            name = Name.identifier("sam\$${superClass.name}\$${wrappers.size}")
            origin = IrDeclarationOrigin.GENERATED_SAM_IMPLEMENTATION
            visibility = DescriptorVisibilities.LOCAL
            setSourceRange(createFor)
        }.apply {
            createThisReceiverParameter()
            superTypes = listOf(superClass.defaultType)
            parent = currentFile
        }

        val field = subclass.addField {
            name = Name.identifier("function")
            type = wrappedFunctionType
            origin = IrDeclarationOrigin.SYNTHETIC_GENERATED_SAM_IMPLEMENTATION
            visibility = DescriptorVisibilities.PRIVATE
            isFinal = true
            setSourceRange(createFor)
        }

        subclass.addConstructor {
            origin = IrDeclarationOrigin.GENERATED_SAM_IMPLEMENTATION
            isPrimary = true
            visibility = DescriptorVisibilities.LOCAL
            setSourceRange(createFor)
        }.apply {
            val parameter = addValueParameter {
                name = field.name
                type = field.type
                origin = subclass.origin
            }

            body = context.createIrBuilder(symbol).irBlockBody(startOffset, endOffset) {
                +irDelegatingConstructorCall(context.irBuiltIns.anyClass.owner.constructors.single())
                +irSetField(irGet(subclass.thisReceiver!!), field, irGet(parameter))
                +IrInstanceInitializerCallImpl(startOffset, endOffset, subclass.symbol, context.irBuiltIns.unitType)
            }
        }

        subclass.addFunction {
            name = superMethod.name
            returnType = superMethod.returnType
            visibility = superMethod.visibility
            modality = Modality.FINAL
            origin = IrDeclarationOrigin.SYNTHETIC_GENERATED_SAM_IMPLEMENTATION
            isSuspend = superMethod.isSuspend
            setSourceRange(createFor)
        }.apply {
            overriddenSymbols = listOf(superMethod.symbol)
            parameters = (listOf(subclass.thisReceiver!!) + superMethod.nonDispatchParameters).map { it.copyTo(this) }
            val invoke = wrappedFunctionClass.functions.single { it.name == OperatorNameConventions.INVOKE }
            body = context.createIrBuilder(symbol).irBlockBody {
                +irReturn(irCall(invoke.symbol, returnType).apply {
                    dispatchReceiver = irGetField(irGet(dispatchReceiverParameter!!), field)
                    nonDispatchParameters.forEach { arguments[it.indexInParameters] = irGet(it) }
                })
            }
        }

        val methods = MethodsFromAnyGeneratorForLowerings(context, subclass, field.origin)
        methods.createEqualsMethodDeclaration().apply {
            val other = nonDispatchParameters.single()
            body = context.createIrBuilder(symbol).irBlockBody {
                +irReturn(
                    irIfThenElse(
                        context.irBuiltIns.booleanType,
                        irIs(irGet(other), subclass.defaultType),
                        irEquals(
                            irGetField(irGet(dispatchReceiverParameter!!), field),
                            irGetField(irImplicitCast(irGet(other), subclass.defaultType), field),
                        ),
                        irFalse(),
                    )
                )
            }
        }
        methods.createHashCodeMethodDeclaration().apply {
            val hashCode = context.irBuiltIns.anyClass.owner.functions.single { it.isHashCode() }
            body = context.createIrBuilder(symbol).irBlockBody {
                +irReturn(irCall(hashCode).apply {
                    dispatchReceiver = irGetField(irGet(dispatchReceiverParameter!!), field)
                })
            }
        }
        subclass.addFakeOverrides(typeSystem)
        return subclass
    }
}
