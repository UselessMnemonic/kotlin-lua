/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.dce

import org.jetbrains.kotlin.ir.IrElement
import org.jetbrains.kotlin.ir.backend.lua.runtime.LuaExceptionClass
import org.jetbrains.kotlin.ir.backend.lua.transformers.irToLua.isExported
import org.jetbrains.kotlin.ir.declarations.*
import org.jetbrains.kotlin.ir.expressions.IrDeclarationReference
import org.jetbrains.kotlin.ir.symbols.IrSimpleFunctionSymbol
import org.jetbrains.kotlin.ir.symbols.UnsafeDuringIrConstructionAPI
import org.jetbrains.kotlin.ir.types.IrType
import org.jetbrains.kotlin.ir.types.classOrNull
import org.jetbrains.kotlin.ir.util.classId
import org.jetbrains.kotlin.ir.visitors.IrTypeVisitorVoid
import org.jetbrains.kotlin.ir.visitors.acceptVoid

/**
 * Compute the declarations needed by one final link, preserving declaration order.
 * Lua emits a class with its entire dispatch table, including inherited bridges
 * and metamethods. Keep that unit intact even for calls through an interface.
 */
@OptIn(UnsafeDuringIrConstructionAPI::class)
internal fun eliminateDeadDeclarations(
    declarations: List<IrDeclaration>,
    source: List<IrDeclaration>,
    mains: List<IrSimpleFunction>,
    runtimeFunctions: Collection<IrSimpleFunctionSymbol>,
    appendResults: IrSimpleFunctionSymbol?,
): List<IrDeclaration> {
    val available = declarations.toHashSet()
    val live = mutableSetOf<IrDeclaration>()
    val worklist = ArrayDeque<IrDeclaration>()

    fun enqueue(declaration: IrDeclaration) {
        var owner = declaration
        while (owner.parent is IrClass) owner = owner.parent as IrClass
        // Top-level accessors and their backing field have the file as their parent.
        val unit = when (owner) {
            is IrSimpleFunction -> owner.correspondingPropertySymbol?.owner
            is IrField -> owner.correspondingPropertySymbol?.owner
            else -> null
        } ?: owner
        if (unit in available && live.add(unit)) worklist.addLast(unit)
    }

    // Lowering already inserted calls to lazy file initializers. Follow those calls
    // like any other edge, keeping even writes whose result is never read.
    val visitor = object : IrTypeVisitorVoid() {
        override fun visitDeclarationReference(expression: IrDeclarationReference) {
            if (expression.symbol.isBound) (expression.symbol.owner as? IrDeclaration)?.let(::enqueue)
            super.visitDeclarationReference(expression)
        }

        override fun visitType(container: IrElement, type: IrType) {
            type.classOrNull?.takeIf { it.isBound }?.let { enqueue(it.owner) }
        }
    }

    mains.forEach(::enqueue)
    for (declaration in source) {
        if (declaration is IrDeclarationWithName && declaration.isExported()) enqueue(declaration)
    }
    // Code generation introduces calls and throws that have no reference in lowered IR.
    runtimeFunctions.forEach { enqueue(it.owner) }
    appendResults?.let { enqueue(it.owner) }
    val exceptions = LuaExceptionClass.entries.mapTo(mutableSetOf()) { it.classId }
    for (declaration in declarations) {
        if (declaration is IrClass && declaration.classId in exceptions) enqueue(declaration)
    }

    while (worklist.isNotEmpty()) worklist.removeFirst().acceptVoid(visitor)
    return declarations.filter { it in live }
}
