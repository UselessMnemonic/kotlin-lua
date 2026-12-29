/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua

import org.jetbrains.kotlin.ir.IrElement
import org.jetbrains.kotlin.ir.declarations.IrClass
import org.jetbrains.kotlin.ir.declarations.IrModuleFragment
import org.jetbrains.kotlin.ir.symbols.UnsafeDuringIrConstructionAPI
import org.jetbrains.kotlin.ir.types.IrType
import org.jetbrains.kotlin.ir.types.classOrNull
import org.jetbrains.kotlin.ir.util.classId
import org.jetbrains.kotlin.ir.visitors.IrTypeVisitorVoid
import org.jetbrains.kotlin.ir.visitors.acceptChildrenVoid
import org.jetbrains.kotlin.lua.config.LuaNativeType
import org.jetbrains.kotlin.lua.config.LuaTarget

const val KLIB_PROPERTY_LUA_NATIVE_TYPES: String = "lua_required_native_types"

private val luauNativeTags = setOf(LuaNativeType.VECTOR.tag, LuaNativeType.BUFFER.tag)

/**
 * Inspect source IR before lowering, including private bodies and nested type arguments.
 * Merely compiling with the optional declarations available imposes no requirement.
 */
@OptIn(UnsafeDuringIrConstructionAPI::class)
fun IrModuleFragment.requiredLuaNativeTypes(): Set<String> = buildSet {
    fun record(klass: IrClass) {
        val native = LuaNativeType.fromClassId(klass.classId) ?: return
        if (native.tag in luauNativeTags) add(native.tag)
    }

    acceptChildrenVoid(object : IrTypeVisitorVoid() {
        override fun visitClass(declaration: IrClass) {
            record(declaration)
            super.visitClass(declaration)
        }

        override fun visitType(container: IrElement, type: IrType) {
            type.classOrNull?.owner?.let(::record)
        }
    })
}

internal fun LuaTarget.supportsNativeTag(tag: String): Boolean = when (this) {
    LuaTarget.LUAU -> tag in luauNativeTags
    LuaTarget.LUA_5_1, LuaTarget.LUA_5_3 -> false
}
