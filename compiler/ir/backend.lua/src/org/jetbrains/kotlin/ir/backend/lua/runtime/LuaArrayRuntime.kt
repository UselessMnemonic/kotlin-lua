/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.runtime

import org.jetbrains.kotlin.lua.ast.*

/** One shared KArray metatable per linked script (KL-009–013). */
internal class LuaArrayRuntime {
    private val metatable = LuaName("KArray")
    private val length = LuaStringLiteral("n".encodeToByteArray())
    private val size = LuaStringLiteral("size".encodeToByteArray())
    private var used = false

    fun length(array: LuaName): LuaIndex = LuaIndex(array, length)

    fun initialize(array: LuaName, count: LuaExpression): List<LuaStatement> {
        used = true
        return listOf(
            LuaIndexAssignment(length(array), count),
            LuaCallStatement(LuaCall(LuaBuiltIns.setmetatable, listOf(array, metatable))),
        )
    }

    // Native result adjustment must happen before calling Kotlin. Neither # nor
    // the contents of the table can distinguish zero results from one nil.
    private val pack = lazy {
        val values = LuaName("values")
        val count = LuaCall(LuaBuiltIns.select, listOf(LuaStringLiteral("#".encodeToByteArray()), LuaVararg))
        val table = LuaLocalVariable(values, LuaTableLiteral(listOf(LuaVararg)))
        val body = LuaBlock(listOf(table) + initialize(values, count), LuaReturn(values))
        LuaLocalFunction(LuaName("packResults"), emptyList(), body, isVararg = true)
    }

    fun packResults(value: LuaExpression): LuaCall = LuaCall(pack.value.name, listOf(value))

    fun declarations(): List<LuaStatement> {
        if (!used) return emptyList()
        val self = LuaName("self")
        val key = LuaName("key")
        val value = LuaName("value")
        val isSize = LuaBinaryOperation(LuaBinaryOperator.EQ, key, size)
        val read = LuaIf(isSize, LuaBlock(emptyList(), LuaReturn(length(self))))
        val error = LuaCall(LuaBuiltIns.error, listOf(LuaStringLiteral("Array size is read-only".encodeToByteArray())))
        val reject = LuaIf(isSize, LuaBlock(listOf(LuaCallStatement(error))))
        val write = LuaCallStatement(LuaCall(LuaBuiltIns.rawset, listOf(self, key, value)))
        fun slot(name: String) = LuaIndex(metatable, LuaStringLiteral(name.encodeToByteArray()))
        return listOf(
            LuaLocalVariable(metatable, LuaEmptyTable),
            LuaFunctionAssignment(slot("__index"), listOf(self, key), LuaBlock(listOf(read))),
            LuaFunctionAssignment(slot("__newindex"), listOf(self, key, value), LuaBlock(listOf(reject, write))),
        ) + if (pack.isInitialized()) listOf(pack.value) else emptyList()
    }
}
