/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.lower

import org.jetbrains.kotlin.backend.common.FileLoweringPass
import org.jetbrains.kotlin.backend.common.lower.AnnotationImplementationMemberGenerator
import org.jetbrains.kotlin.ir.IrElement
import org.jetbrains.kotlin.ir.backend.lua.LuaBackendContext
import org.jetbrains.kotlin.ir.builders.irCall
import org.jetbrains.kotlin.ir.builders.irEquals
import org.jetbrains.kotlin.ir.declarations.IrClass
import org.jetbrains.kotlin.ir.declarations.IrConstructor
import org.jetbrains.kotlin.ir.declarations.IrFile
import org.jetbrains.kotlin.ir.declarations.IrModuleFragment
import org.jetbrains.kotlin.ir.declarations.IrSimpleFunction
import org.jetbrains.kotlin.ir.expressions.IrCall
import org.jetbrains.kotlin.ir.expressions.IrConstructorCall
import org.jetbrains.kotlin.ir.expressions.IrExpression
import org.jetbrains.kotlin.ir.expressions.impl.IrCallImpl
import org.jetbrains.kotlin.ir.symbols.IrClassSymbol
import org.jetbrains.kotlin.ir.symbols.UnsafeDuringIrConstructionAPI
import org.jetbrains.kotlin.ir.types.classOrNull
import org.jetbrains.kotlin.ir.util.SymbolTable
import org.jetbrains.kotlin.ir.util.constructedClass
import org.jetbrains.kotlin.ir.util.defaultType
import org.jetbrains.kotlin.ir.util.getSimpleFunction
import org.jetbrains.kotlin.ir.util.isAnnotationClass
import org.jetbrains.kotlin.ir.util.isHashCode
import org.jetbrains.kotlin.ir.util.kotlinFqName
import org.jetbrains.kotlin.ir.util.primaryConstructor
import org.jetbrains.kotlin.ir.util.properties
import org.jetbrains.kotlin.ir.visitors.IrElementTransformerVoid
import org.jetbrains.kotlin.ir.visitors.IrVisitorVoid
import org.jetbrains.kotlin.ir.visitors.acceptChildrenVoid
import org.jetbrains.kotlin.ir.visitors.transformChildrenVoid
import org.jetbrains.kotlin.name.FqName

/** Like JS, materialize annotation instances on the original class, without a synthetic subclass. */
@OptIn(UnsafeDuringIrConstructionAPI::class)
internal class LuaAnnotationImplementationLowering(
    private val backend: LuaBackendContext,
    private val modules: List<IrModuleFragment>,
) : FileLoweringPass {
    private val symbolTable by lazy { SymbolTable(signaturer = null, backend.irFactory) }
    private val generated = mutableSetOf<IrClass>()
    private val contentEquals by lazy { arrayFunctions("contentEquals") }
    private val contentHashCode by lazy { arrayFunctions("contentHashCode") }

    private fun arrayFunctions(name: String): Map<IrClassSymbol?, IrSimpleFunction> {
        val fqName = FqName("kotlin.collections.$name")
        return modules.asSequence().flatMap { it.files }.flatMap { it.declarations }
            .filterIsInstance<IrSimpleFunction>()
            .filter { it.kotlinFqName == fqName }
            .associateBy { it.parameters.first().type.classOrNull }
    }

    override fun lower(irFile: IrFile) {
        irFile.acceptChildrenVoid(object : IrVisitorVoid() {
            override fun visitElement(element: IrElement) = element.acceptChildrenVoid(this)

            override fun visitConstructor(declaration: IrConstructor) {
                if (!declaration.constructedClass.isAnnotationClass) super.visitConstructor(declaration)
            }

            override fun visitConstructorCall(expression: IrConstructorCall) {
                val klass = expression.symbol.owner.constructedClass
                if (klass.isAnnotationClass && generated.add(klass)) {
                    implement(klass)
                    klass.primaryConstructor?.acceptChildrenVoid(this)
                }
                super.visitConstructorCall(expression)
            }
        })
    }

    private fun implement(klass: IrClass) {
        val generator = AnnotationImplementationMemberGenerator(
            backend, symbolTable, klass, "@" + klass.kotlinFqName.asString(), forbidDirectFieldAccess = false
        ) { type, left, right ->
            if (type.classOrNull in backend.symbols.arrayKinds) {
                irCall(contentEquals.getValue(type.classOrNull).symbol).apply {
                    arguments[0] = left
                    arguments[1] = right
                }
            } else irEquals(left, right)
        }
        val properties = klass.properties.filterNot { it.isFakeOverride }.toList()
        fun method(name: String) = requireNotNull(klass.symbol.getSimpleFunction(name)).owner.apply {
            isFakeOverride = false
            dispatchReceiverParameter?.type = klass.defaultType
        }
        generator.generateEqualsUsingGetters(method("equals"), klass.defaultType, properties)
        val hashCode = method("hashCode")
        generator.generateHashCodeMethod(hashCode, properties)
        // Unsigned arrays are value classes. The shared generator emits a regular
        // hashCode call, but an annotation compares these properties by content.
        hashCode.transformChildrenVoid(object : IrElementTransformerVoid() {
            override fun visitCall(expression: IrCall): IrExpression {
                val callee = expression.symbol.owner
                if (!callee.isHashCode() || !backend.symbols.isUnsignedArrayMember(callee)) return super.visitCall(expression)
                val receiver = requireNotNull(expression.dispatchReceiver)
                val hash = contentHashCode.getValue(receiver.type.classOrNull)
                return IrCallImpl(expression.startOffset, expression.endOffset, expression.type, hash.symbol).apply {
                    arguments[0] = receiver
                }
            }
        })
        generator.generateToStringMethod(method("toString"), properties)
    }
}
