/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.transformers.irToLua

import org.jetbrains.kotlin.ir.backend.lua.runtime.LuaBuiltIns
import org.jetbrains.kotlin.ir.declarations.IrAnnotationContainer
import org.jetbrains.kotlin.ir.declarations.IrDeclarationWithName
import org.jetbrains.kotlin.ir.declarations.IrFile
import org.jetbrains.kotlin.ir.expressions.IrConst
import org.jetbrains.kotlin.ir.util.getAnnotation
import org.jetbrains.kotlin.lua.ast.*
import org.jetbrains.kotlin.name.ClassId
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.name.Name

internal val luaModule = ClassId.topLevel(FqName("kotlin.lua.LuaModule"))
internal val luaQualifier = ClassId.topLevel(FqName("kotlin.lua.LuaQualifier"))

/** KL-027. Record only value imports, in first-use order. The loader interprets the exact module ID. */
internal class LuaImports {
    private val modules = mutableMapOf<String, LuaName>()

    fun declarations(): List<LuaStatement> = modules.map { [id, name] ->
        LuaLocalVariable(name, LuaCall(LuaBuiltIns.require, listOf(LuaStringLiteral(id.encodeToByteArray()))))
    }

    private fun IrAnnotationContainer.argument(annotation: ClassId, parameter: String): String? {
        val call = getAnnotation(annotation.asSingleFqName()) ?: return null
        return (call.argumentMapping[Name.identifier(parameter)] as? IrConst)?.value as? String
            ?: throw LuaCodegenException("Expected a constant string for '@${annotation.shortClassName}'.")
    }

    fun resolve(
        declaration: IrDeclarationWithName,
        globals: () -> LuaName,
        temporary: (LuaExpression) -> LuaName,
    ): LuaExpression {
        val file = declaration.parent as? IrFile
        val direct = declaration.argument(luaModule, "name")
        val id = direct ?: file?.argument(luaModule, "name")
        val path = declaration.argument(luaQualifier, "value") ?: file?.argument(luaQualifier, "value")
        var value: LuaExpression = if (id == null) globals() else modules.getOrPut(id) { LuaName("module${modules.size}") }
        for (key in path?.split('.').orEmpty()) {
            value = LuaIndex(value as? LuaName ?: temporary(value), LuaStringLiteral(key.encodeToByteArray()))
        }
        if (direct != null) return value
        return declaration.nativeSlot(value as? LuaName ?: temporary(value))
    }
}

internal fun IrDeclarationWithName.nativeSlot(owner: LuaName): LuaIndex {
    val key = explicitLuaName() ?: name.asString()
    return LuaIndex(owner, LuaStringLiteral(key.encodeToByteArray()))
}
