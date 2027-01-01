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
import org.jetbrains.kotlin.ir.builders.irGetObject
import org.jetbrains.kotlin.ir.builders.irSetField
import org.jetbrains.kotlin.ir.declarations.*
import org.jetbrains.kotlin.ir.expressions.IrBlockBody
import org.jetbrains.kotlin.ir.symbols.UnsafeDuringIrConstructionAPI
import org.jetbrains.kotlin.ir.types.isAny
import org.jetbrains.kotlin.ir.types.isUnit
import org.jetbrains.kotlin.ir.util.companionObject
import org.jetbrains.kotlin.ir.util.isEnumClass
import org.jetbrains.kotlin.ir.util.patchDeclarationParents
import org.jetbrains.kotlin.name.Name

internal val LUA_PROPERTY_INITIALIZER by IrDeclarationOriginImpl.Synthetic

/** Like K/JS PropertyLazyInitLowering, insert calls before inlining so inline entry points retain the guard. */
@OptIn(UnsafeDuringIrConstructionAPI::class)
internal class LuaPropertyLazyInitLowering(private val context: LoweringContext) : FileLoweringPass {
    override fun lower(irFile: IrFile) {
        lowerContainer(irFile)
    }

    private fun lowerContainer(owner: IrDeclarationContainer) {
        val members = owner.declarations
        for (nested in members.filterIsInstance<IrClass>()) {
            if (!nested.isExternal) lowerContainer(nested)
        }
        val properties = members.filterIsInstance<IrProperty>().filter {
            !it.isConst && !it.isFakeOverride && (owner is IrFile || it.getter?.isStaticMethodOfClass == true)
        }
        val fields = properties.mapNotNull { it.backingField }.filter { it.initializer != null }.toSet()
        // A static function can trigger initialization of its superclass even if
        // its own class has no initialized fields.
        val staticFunctions = members.filterIsInstance<IrSimpleFunction>().filter {
            it.dispatchReceiverParameter == null && !it.isFakeOverride && it.origin != IrDeclarationOrigin.ENUM_CLASS_SPECIAL_MEMBER
        }
        if (fields.isEmpty() && (owner is IrFile ||
                properties.isEmpty() && staticFunctions.isEmpty() && !owner.hasCompanionInitializer())
        ) return

        val init = context.irFactory.buildFun {
            name = Name.special("<init properties>")
            origin = LUA_PROPERTY_INITIALIZER
            visibility = DescriptorVisibilities.PRIVATE
            returnType = context.irBuiltIns.unitType
        }.apply {
            parent = owner
            body = context.createIrBuilder(symbol).irBlockBody {
                // WebStaticInitializersDeclarationLowering runs the companion object
                // between the two surrounding blocks, in source order.
                for (member in members) {
                    if (member is IrClass && member.isCompanion) +irGetObject(member.symbol)
                    val field = (member as? IrProperty)?.backingField ?: continue
                    if (field !in fields) continue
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

        staticFunctions.forEach(::guard)
        for (property in properties) {
            property.getter?.let(::guard)
            property.setter?.let(::guard)
        }
        members += init
    }

    // Like WebStaticInitializersDeclarationLowering, include observable companion initialization.
    // At this point Lua properties still own their backing fields. Enums have a separate guard.
    private fun IrDeclarationContainer.hasCompanionInitializer(): Boolean {
        if (this !is IrClass || isEnumClass) return false
        val companion = companionObject()?.takeUnless { it.isExternal } ?: return false
        return companion.superTypes.any { !it.isAny() } || companion.declarations.any {
            it is IrAnonymousInitializer || it is IrField || it is IrProperty && it.backingField != null
        }
    }
}
