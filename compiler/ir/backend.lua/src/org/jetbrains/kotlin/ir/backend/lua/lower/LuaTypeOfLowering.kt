/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.lower

import org.jetbrains.kotlin.backend.common.FileLoweringPass
import org.jetbrains.kotlin.backend.common.IrElementTransformerVoidWithContext
import org.jetbrains.kotlin.backend.common.compilationException
import org.jetbrains.kotlin.backend.common.lower.createIrBuilder
import org.jetbrains.kotlin.ir.backend.lua.LuaBackendContext
import org.jetbrains.kotlin.ir.backend.lua.runtime.LuaRuntimeIntrinsic
import org.jetbrains.kotlin.ir.builders.*
import org.jetbrains.kotlin.ir.declarations.*
import org.jetbrains.kotlin.ir.expressions.IrCall
import org.jetbrains.kotlin.ir.expressions.IrExpression
import org.jetbrains.kotlin.ir.expressions.impl.IrClassReferenceImpl
import org.jetbrains.kotlin.ir.symbols.IrClassSymbol
import org.jetbrains.kotlin.ir.symbols.IrTypeParameterSymbol
import org.jetbrains.kotlin.ir.symbols.UnsafeDuringIrConstructionAPI
import org.jetbrains.kotlin.ir.types.*
import org.jetbrains.kotlin.ir.util.isTypeOfIntrinsic
import org.jetbrains.kotlin.ir.util.kotlinFqName
import org.jetbrains.kotlin.types.Variance

internal enum class LuaTypeFactory(val functionName: String) {
    TYPE("createKType"),
    DYNAMIC("createDynamicKType"),
    PARAMETER("createKTypeParameter"),
    STAR("getStarKTypeProjection"),
    INVARIANT("createInvariantKTypeProjection"),
    IN("createContravariantKTypeProjection"),
    OUT("createCovariantKTypeProjection"),
}

/** Like JS ClassReferenceLowering, expand typeOf after reified arguments have been substituted. */
@OptIn(UnsafeDuringIrConstructionAPI::class)
internal class LuaTypeOfLowering(private val backend: LuaBackendContext, modules: List<IrModuleFragment>) : FileLoweringPass {
    private val factories by lazy {
        modules.asSequence().flatMap { it.files }.flatMap { it.declarations }
            .filterIsInstance<IrSimpleFunction>().filter { it.kotlinFqName.parent().asString() == "kotlin.lua.internal" }
            .associateBy { it.name.asString() }
    }

    private val kClassType by lazy {
        // Use the linked KClass declaration, not the frontend built-in stub.
        val factory = factories[LuaRuntimeIntrinsic.CREATE_KCLASS.functionName]
            ?: compilationException("Missing createKClass in the Kotlin/Lua standard library", null)
        requireNotNull(factory.returnType.classOrNull).starProjectedType
    }

    override fun lower(irFile: IrFile) {
        irFile.transformChildren(Transformer(), null)
    }

    private inner class Transformer : IrElementTransformerVoidWithContext() {
        override fun visitCall(expression: IrCall): IrExpression {
            if (!expression.symbol.isTypeOfIntrinsic()) return super.visitCall(expression)
            val builder = backend.createIrBuilder(currentScope!!.scope.scopeOwnerSymbol, expression.startOffset, expression.endOffset)
            return builder.createKType(requireNotNull(expression.typeArguments[0]), hashSetOf())
        }

        private fun function(factory: LuaTypeFactory): IrSimpleFunction =
            factories[factory.functionName]
                ?: compilationException("Missing ${factory.functionName} in the Kotlin/Lua standard library", null)

        private fun IrBuilder.call(factory: LuaTypeFactory, vararg args: IrExpression): IrCall =
            irCall(function(factory).symbol).apply {
                args.forEachIndexed { index, argument -> arguments[index] = argument }
            }

        private fun IrBuilder.createKType(type: IrType, visited: MutableSet<IrTypeParameter>): IrExpression {
            if (type is IrDynamicType) return call(LuaTypeFactory.DYNAMIC)
            if (type !is IrSimpleType) compilationException("Unexpected type in typeOf", type)
            val classifier = when (val symbol = type.classifier) {
                is IrClassSymbol -> IrClassReferenceImpl(
                    startOffset, endOffset, kClassType, symbol, symbol.starProjectedType,
                )
                is IrTypeParameterSymbol -> createKTypeParameter(symbol.owner, visited)
                else -> compilationException("Unexpected classifier in typeOf", type)
            }
            val projections = type.arguments.map { createKTypeProjection(it, visited) }
            val elementType = function(LuaTypeFactory.STAR).returnType
            return call(LuaTypeFactory.TYPE, classifier, irVararg(elementType, projections), irBoolean(type.isMarkedNullable()))
        }

        private fun IrBuilder.createKTypeProjection(argument: IrTypeArgument, visited: MutableSet<IrTypeParameter>): IrExpression {
            if (argument !is IrTypeProjection) return call(LuaTypeFactory.STAR)
            val factory = when (argument.variance) {
                Variance.INVARIANT -> LuaTypeFactory.INVARIANT
                Variance.IN_VARIANCE -> LuaTypeFactory.IN
                Variance.OUT_VARIANCE -> LuaTypeFactory.OUT
            }
            return call(factory, createKType(argument.type, visited))
        }

        private fun IrBuilder.createKTypeParameter(parameter: IrTypeParameter, visited: MutableSet<IrTypeParameter>): IrExpression {
            // KT-40173: the JS and Wasm representation cannot express recursive bounds either.
            if (!visited.add(parameter)) compilationException("Recursive bounds in typeOf are not supported", parameter)
            val bounds = parameter.superTypes.map { createKType(it, visited) }
            visited.remove(parameter)
            val elementType = function(LuaTypeFactory.INVARIANT).parameters.single().type
            return call(
                LuaTypeFactory.PARAMETER,
                irString(parameter.name.asString()),
                irVararg(elementType, bounds),
                irString(parameter.variance.label),
                irBoolean(parameter.isReified),
                irString(parameter.parent.kotlinFqName.asString()),
            )
        }
    }
}
