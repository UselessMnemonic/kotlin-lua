/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.transformers.irToLua

import org.jetbrains.kotlin.ir.declarations.IrDeclaration
import org.jetbrains.kotlin.ir.declarations.IrSimpleFunction
import org.jetbrains.kotlin.ir.expressions.IrConst
import org.jetbrains.kotlin.ir.util.getAnnotation
import org.jetbrains.kotlin.ir.util.hasAnnotation
import org.jetbrains.kotlin.ir.util.kotlinFqName
import org.jetbrains.kotlin.name.ClassId
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.name.Name

internal val luaExport = ClassId.topLevel(FqName("kotlin.lua.LuaExport"))
internal val luaName = ClassId.topLevel(FqName("kotlin.lua.LuaName"))

private fun IrSimpleFunction.explicitLuaName(): String? {
    val annotation = getAnnotation(luaName.asSingleFqName()) ?: return null
    val argument = annotation.argumentMapping[Name.identifier("name")]
    return (argument as? IrConst)?.value as? String
        ?: throw LuaCodegenException("Expected a constant Lua name for '$kotlinFqName'.")
}

/** KL-027. Only the root module contributes public keys, regardless of output granularity. */
internal fun collectLuaExports(source: List<IrDeclaration>): Map<String, IrSimpleFunction> {
    val exports = mutableMapOf<String, IrSimpleFunction>()
    for (declaration in source) {
        if (!declaration.hasAnnotation(luaExport)) continue
        if (declaration !is IrSimpleFunction) throw LuaCodegenException("Lua property exports are not supported yet.")
        val key = declaration.explicitLuaName() ?: declaration.name.asString()
        val previous = exports.put(key, declaration) ?: continue
        throw LuaCodegenException("Duplicate Lua export '$key' for '${previous.kotlinFqName}' and '${declaration.kotlinFqName}'.")
    }
    return exports
}
