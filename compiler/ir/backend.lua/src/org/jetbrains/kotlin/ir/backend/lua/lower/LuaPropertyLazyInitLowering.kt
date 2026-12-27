/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.lower

import org.jetbrains.kotlin.backend.common.FileLoweringPass
import org.jetbrains.kotlin.backend.common.LoweringContext
import org.jetbrains.kotlin.backend.common.lower.createIrBuilder
import org.jetbrains.kotlin.descriptors.DescriptorVisibilities
import org.jetbrains.kotlin.ir.builders.declarations.buildFun
import org.jetbrains.kotlin.ir.builders.irBlockBody
import org.jetbrains.kotlin.ir.builders.irCall
import org.jetbrains.kotlin.ir.builders.irSetField
import org.jetbrains.kotlin.ir.declarations.*
import org.jetbrains.kotlin.ir.expressions.IrBlockBody
import org.jetbrains.kotlin.ir.symbols.UnsafeDuringIrConstructionAPI
import org.jetbrains.kotlin.ir.types.isUnit
import org.jetbrains.kotlin.ir.util.patchDeclarationParents
import org.jetbrains.kotlin.name.Name

internal val LUA_FILE_INITIALIZER by IrDeclarationOriginImpl.Synthetic

/** Like K/JS PropertyLazyInitLowering, insert calls before inlining so inline entry points retain the guard. */
@OptIn(UnsafeDuringIrConstructionAPI::class)
internal class LuaPropertyLazyInitLowering(private val context: LoweringContext) : FileLoweringPass {
    override fun lower(irFile: IrFile) {
        val properties = irFile.declarations.filterIsInstance<IrProperty>().filterNot { it.isConst }
        val fields = properties.mapNotNull { it.backingField }.filter { it.initializer != null }
        if (fields.isEmpty()) return

        val init = context.irFactory.buildFun {
            name = Name.special("<init properties>")
            origin = LUA_FILE_INITIALIZER
            visibility = DescriptorVisibilities.PRIVATE
            returnType = context.irBuiltIns.unitType
        }.apply {
            parent = irFile
            body = context.createIrBuilder(symbol).irBlockBody {
                for (field in fields) {
                    val value = requireNotNull(field.initializer).expression
                    field.initializer = null
                    value.patchDeclarationParents(this@apply)
                    if (field.type.isUnit()) +value else +irSetField(null, field, value)
                }
            }
        }

        fun guard(function: IrSimpleFunction) {
            val body = function.body as? IrBlockBody ?: return
            body.statements.add(0, context.createIrBuilder(function.symbol).irCall(init))
        }

        irFile.declarations.filterIsInstance<IrSimpleFunction>().forEach(::guard)
        for (property in properties) {
            property.getter?.let(::guard)
            property.setter?.let(::guard)
        }
        irFile.declarations += init
    }
}
