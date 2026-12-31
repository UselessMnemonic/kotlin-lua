/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.lower

import org.jetbrains.kotlin.backend.common.FileLoweringPass
import org.jetbrains.kotlin.backend.common.lower.AbstractValueUsageTransformer
import org.jetbrains.kotlin.backend.common.lower.DeclarationIrBuilder
import org.jetbrains.kotlin.descriptors.ClassKind
import org.jetbrains.kotlin.ir.IrStatement
import org.jetbrains.kotlin.ir.backend.lua.BackendLuaSymbols
import org.jetbrains.kotlin.ir.backend.lua.LuaStatementOrigin
import org.jetbrains.kotlin.ir.builders.*
import org.jetbrains.kotlin.ir.declarations.IrFile
import org.jetbrains.kotlin.ir.declarations.IrParameterKind
import org.jetbrains.kotlin.ir.declarations.IrSimpleFunction
import org.jetbrains.kotlin.ir.declarations.IrValueParameter
import org.jetbrains.kotlin.ir.expressions.*
import org.jetbrains.kotlin.ir.expressions.impl.IrCompositeImpl
import org.jetbrains.kotlin.ir.symbols.IrSimpleFunctionSymbol
import org.jetbrains.kotlin.ir.symbols.IrTypeParameterSymbol
import org.jetbrains.kotlin.ir.symbols.UnsafeDuringIrConstructionAPI
import org.jetbrains.kotlin.ir.types.*
import org.jetbrains.kotlin.ir.util.allOverridden
import org.jetbrains.kotlin.ir.util.classId
import org.jetbrains.kotlin.ir.util.isNullConst
import org.jetbrains.kotlin.ir.util.isNullable
import org.jetbrains.kotlin.ir.util.parentAsClass
import org.jetbrains.kotlin.ir.visitors.transformChildrenVoid
import org.jetbrains.kotlin.name.StandardClassIds

// Like K/JS AutoboxingTransformer, use the declaration's parameter and
// result types to distinguish erased storage from typed operations.
@OptIn(UnsafeDuringIrConstructionAPI::class)
internal class LuaBoxingLowering(private val symbols: BackendLuaSymbols, private val boxLong: Boolean) :
    AbstractValueUsageTransformer(symbols.builtIns), FileLoweringPass {
    override fun lower(irFile: IrFile): Unit = irFile.transformChildrenVoid(this)

    private fun IrType.erased(): Boolean =
        classOrNull == irBuiltIns.anyClass || classOrNull?.owner?.classId == StandardClassIds.Number || classifierOrNull is IrTypeParameterSymbol ||
                classOrNull?.owner?.kind == ClassKind.INTERFACE

    private fun IrType.boxAtDynamicBoundary(): Boolean =
        classOrNull in symbols.unsignedKinds || (boxLong && classOrNull == irBuiltIns.longClass)

    private fun IrType.requiresBox(): Boolean = classOrNull == irBuiltIns.charClass || boxAtDynamicBoundary()

    private fun IrExpression.wrap(origin: IrStatementOrigin, resultType: IrType = type): IrExpression =
        IrCompositeImpl(startOffset, endOffset, resultType, origin, listOf(this))

    private fun IrExpression.useAsDynamic(): IrExpression =
        if (type.boxAtDynamicBoundary()) wrap(LuaStatementOrigin.BOX_SCALAR) else this

    override fun IrExpression.useAs(type: IrType): IrExpression = when {
        type is IrDynamicType -> useAsDynamic()
        // A final upper bound (e.g. T : Char) allows a typed use without a cast in IR.
        this.type.classifierOrNull is IrTypeParameterSymbol && type.requiresBox() -> wrap(LuaStatementOrigin.UNBOX_SCALAR, type)
        this.type.requiresBox() && type.erased() -> wrap(LuaStatementOrigin.BOX_SCALAR)
        else -> this
    }

    override fun visitDynamicOperatorExpression(expression: IrDynamicOperatorExpression): IrExpression {
        expression.transformChildrenVoid(this)
        // Native call arguments, table keys and writes have no declared parameters.
        expression.arguments.replaceAll { it.useAsDynamic() }
        return expression
    }

    override fun useAsVarargElement(element: IrExpression, expression: IrVararg): IrExpression = when {
        expression.varargElementType is IrDynamicType -> element.useAsDynamic()
        expression.type.classOrNull == irBuiltIns.arrayClass -> element.useAs(irBuiltIns.anyNType)
        else -> element
    }

    override fun IrExpression.useInTypeOperator(operator: IrTypeOperator, typeOperand: IrType): IrExpression =
        when (operator) {
            // visitTypeOperator unboxes the result after the cast has checked the boxed value.
            IrTypeOperator.CAST, IrTypeOperator.SAFE_CAST, IrTypeOperator.IMPLICIT_CAST ->
                if (typeOperand.requiresBox()) this else useAs(typeOperand)
            else -> this
        }

    // FunctionN.invoke receives and returns erased values. A reference adapter's
    // leading bound arguments are captures, not arguments supplied by invoke.
    private val adapters = mutableMapOf<IrSimpleFunction, Int>()

    override fun visitRichFunctionReference(expression: IrRichFunctionReference): IrExpression {
        val function = expression.invokeFunction
        adapters[function] = expression.boundValues.size
        try {
            return super.visitRichFunctionReference(expression)
        } finally {
            adapters.remove(function)
        }
    }

    // KProperty.get and KMutableProperty.set have the same erased boundaries as invoke.
    override fun visitRichPropertyReference(expression: IrRichPropertyReference): IrExpression {
        val getter = expression.getterFunction
        val setter = expression.setterFunction
        adapters[getter] = expression.boundValues.size
        if (setter != null) adapters[setter] = expression.boundValues.size
        try {
            return super.visitRichPropertyReference(expression)
        } finally {
            adapters.remove(getter)
            if (setter != null) adapters.remove(setter)
        }
    }

    // The concrete implementation and its generic callers share a dispatch slot.
    // For example Grouping<Char, K>.keyOf receives a boxed character even when
    // the implementation uses the character as a primitive code unit.
    private fun IrValueParameter.needsErasedArgument(): Boolean {
        if (kind != IrParameterKind.Regular || !type.requiresBox()) return false
        val function = parent as? IrSimpleFunction ?: return false
        adapters[function]?.let { return indexInParameters >= it }
        // Scalar built-ins implement Comparable but their typed operators are intrinsics.
        if (function.dispatchReceiverParameter?.type?.requiresBox() == true) return false
        return function.overriddenSymbols.any {
            val inherited = it.owner.parameters[indexInParameters]
            inherited.type.erased() || inherited.needsErasedArgument()
        }
    }

    override fun visitSimpleFunction(declaration: IrSimpleFunction): IrStatement {
        val result = super.visitSimpleFunction(declaration)
        val body = declaration.body as? IrBlockBody ?: return result
        if (declaration.overriddenSymbols.isEmpty()) return result
        if (addSpecialBridgeGuard(declaration, body)) return result

        // Like K/JS BridgesConstruction, cast erased parameters to the implementation signature.
        // Lua shares one dispatch slot, so check the incoming value before any unboxing reads.
        val builder = DeclarationIrBuilder(IrGeneratorContextBase(irBuiltIns), declaration.symbol)
        var index = 0
        for (parameter in declaration.parameters) {
            if (parameter.kind != IrParameterKind.Regular || parameter.type.isNullableAny()) continue
            val target = parameter.type.classifierOrNull ?: continue
            if (target is IrTypeParameterSymbol && target.owner.superTypes.all { it.isNullableAny() }) continue
            if (declaration.overriddenSymbols.none {
                    val inherited = it.owner.parameters[parameter.indexInParameters].type.classifierOrNull
                    inherited is IrTypeParameterSymbol && inherited != target
                }
            ) continue
            with(builder) {
                val argument = irImplicitCast(irGet(parameter), irBuiltIns.anyNType)
                body.statements.add(index++, irAs(argument, parameter.type))
            }
        }
        return result
    }

    private fun addSpecialBridgeGuard(declaration: IrSimpleFunction, body: IrBlockBody): Boolean {
        val parameter = declaration.parameters.singleOrNull { it.kind == IrParameterKind.Regular } ?: return false
        // Match the single-argument contracts in SpecialBridgeMethods. The guard also applies
        // to unboxed parameters and type parameters with a checkable upper bound.
        val name = declaration.name.asString()
        val contract = when (name) {
            "contains" -> StandardClassIds.Collection
            "remove" -> StandardClassIds.MutableCollection
            "indexOf", "lastIndexOf" -> StandardClassIds.List
            "containsKey", "containsValue", "get" -> StandardClassIds.Map
            else -> return false
        }
        val type = parameter.type
        if (type.isNullableAny()) return false
        val typeParameter = type.classifierOrNull as? IrTypeParameterSymbol
        if (typeParameter != null && type.isNullable() && typeParameter.owner.superTypes.all { it.isNullableAny() }) return false

        val overridden = declaration.allOverridden()
        val mapRemove = name == "remove" && overridden.any { it.parentAsClass.classId == StandardClassIds.MutableMap }
        if (!mapRemove && overridden.none { it.parentAsClass.classId == contract }) return false

        // Insert after visiting the body so the argument stays boxed for the type check.
        with(DeclarationIrBuilder(IrGeneratorContextBase(irBuiltIns), declaration.symbol)) {
            val argument = irImplicitCast(irGet(parameter), irBuiltIns.anyNType)
            val fallback = when {
                contract == StandardClassIds.List -> irInt(-1)
                name == "get" || mapRemove -> irNull()
                else -> irFalse()
            }
            body.statements.add(0, irIfThen(irBuiltIns.unitType, irNotIs(argument, parameter.type), irReturn(fallback)))
        }
        return true
    }

    override fun visitGetValue(expression: IrGetValue): IrExpression {
        val parameter = expression.symbol.owner as? IrValueParameter
        return if (parameter?.needsErasedArgument() == true) expression.wrap(LuaStatementOrigin.UNBOX_SCALAR) else expression
    }

    override fun IrExpression.useAsValueArgument(expression: IrFunctionAccessExpression, parameter: IrValueParameter): IrExpression {
        if (expression.symbol == symbols.nullableToString || expression.symbol in symbols.printlnSymbols) return this
        if (expression.symbol == irBuiltIns.eqeqSymbol) {
            // Boxing a nullable payload for its own null check would recurse into the box factory.
            if (expression.arguments.any { it?.isNullConst() == true }) return this
            if (expression.arguments.all { it?.type?.classOrNull in symbols.unsignedKinds }) return this
            if (expression.arguments.all { it?.type?.classOrNull == irBuiltIns.charClass }) return this
            if (expression.arguments.all { it?.type?.classOrNull == irBuiltIns.longClass }) return this
        }
        return if (parameter.needsErasedArgument()) useAs(irBuiltIns.anyNType) else useAsValue(parameter)
    }

    // A concrete override shares its inherited dispatch slot. For example,
    // CharIterator.next must also supply Iterator<T>.next's erased result.
    private fun IrSimpleFunction.needsErasedResult(): Boolean =
        isSuspend || returnType.requiresBox() && (this in adapters || overriddenSymbols.any {
            it.owner.returnType.erased() || it.owner.needsErasedResult()
        })

    // Immediate and resumed values share the erased Continuation result representation.
    override fun visitReturn(expression: IrReturn): IrExpression {
        val target = expression.returnTargetSymbol as? IrSimpleFunctionSymbol
        if (target?.owner?.needsErasedResult() != true) return super.visitReturn(expression)
        expression.transformChildrenVoid(this)
        val value = expression.value
        expression.value = if (value is IrComposite && value.origin == LuaStatementOrigin.UNBOX_SCALAR) {
            value.statements.single() as IrExpression
        } else {
            value.useAs(irBuiltIns.anyNType)
        }
        return expression
    }

    override fun visitFunctionAccess(expression: IrFunctionAccessExpression): IrExpression {
        val result = super.visitFunctionAccess(expression)
        return if (expression.type.requiresBox() && (expression.symbol.owner.returnType.erased() ||
                    (expression.symbol as? IrSimpleFunctionSymbol)?.owner?.needsErasedResult() == true))
            result.wrap(LuaStatementOrigin.UNBOX_SCALAR) else result
    }

    override fun visitTypeOperator(expression: IrTypeOperatorCall): IrExpression {
        val result = super.visitTypeOperator(expression)
        val checkedDynamic = expression.argument.type is IrDynamicType &&
                (expression.operator == IrTypeOperator.CAST || expression.operator == IrTypeOperator.SAFE_CAST)
        return if (expression.type.requiresBox() && (expression.argument.type.erased() || checkedDynamic))
            result.wrap(LuaStatementOrigin.UNBOX_SCALAR) else result
    }

    override fun visitStringConcatenation(expression: IrStringConcatenation): IrExpression {
        expression.transformChildrenVoid(this)
        return expression
    }
}
