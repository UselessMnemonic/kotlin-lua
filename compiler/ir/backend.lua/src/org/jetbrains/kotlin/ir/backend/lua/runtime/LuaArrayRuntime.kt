/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.runtime

import org.jetbrains.kotlin.lua.ast.*

internal enum class LuaArrayKind(val metatable: LuaName) {
    GENERIC(LuaName("KArray")),
    BOOLEAN(LuaName("KBooleanArray")),
    BYTE(LuaName("KByteArray")),
    SHORT(LuaName("KShortArray")),
    CHAR(LuaName("KCharArray")),
    INT(LuaName("KIntArray")),
    LONG(LuaName("KLongArray")),
    UBYTE(LuaName("KUByteArray")),
    USHORT(LuaName("KUShortArray")),
    UINT(LuaName("KUIntArray")),
    ULONG(LuaName("KULongArray")),
    FLOAT(LuaName("KFloatArray")),
    DOUBLE(LuaName("KDoubleArray")),
}

/** One shared metatable per array kind used by the script (KL-009–013). */
internal class LuaArrayRuntime {
    private val used = mutableSetOf<LuaName>()

    private fun metatable(kind: LuaArrayKind): LuaName = kind.metatable.also { used += it }

    fun matches(value: LuaName, kind: LuaArrayKind): LuaExpression =
        LuaCall(LuaBuiltIns.rawequal, listOf(LuaCall(LuaBuiltIns.getmetatable, listOf(value)), metatable(kind)))

    private val length = LuaStringLiteral("n".encodeToByteArray())
    private val size = LuaStringLiteral("size".encodeToByteArray())

    fun length(array: LuaName): LuaIndex = LuaIndex(array, length)

    /** Kotlin indices are zero-based. Translate exactly once, at the packed table boundary. */
    fun element(array: LuaName, index: LuaExpression): LuaIndex {
        val key = when (index) {
            is LuaIntegerLiteral -> LuaIntegerLiteral(index.value + 1)
            else -> LuaBinaryOperation(LuaBinaryOperator.ADD, index, LuaIntegerLiteral(1))
        }
        return slot(array, key)
    }

    /** Traversal and bulk copies already use physical keys 1..n. */
    fun slot(array: LuaName, key: LuaExpression): LuaIndex = LuaIndex(array, key)

    fun initialize(array: LuaName, count: LuaExpression, kind: LuaArrayKind = LuaArrayKind.GENERIC): List<LuaStatement> {
        return listOf(
            LuaIndexAssignment(length(array), count),
            LuaCallStatement(LuaCall(LuaBuiltIns.setmetatable, listOf(array, metatable(kind)))),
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

    private val memberKeys = mutableMapOf<LuaName, MutableList<LuaExpression>>()

    fun bindMember(kind: LuaArrayKind, key: LuaExpression, function: LuaName): LuaStatement {
        val table = metatable(kind)
        memberKeys.getOrPut(table) { mutableListOf() } += key
        return LuaIndexAssignment(LuaIndex(table, key), function)
    }

    fun declarations(): List<LuaStatement> =
        used.flatMap(::declareMetatable) + if (pack.isInitialized()) listOf(pack.value) else emptyList()

    private fun declareMetatable(metatable: LuaName): List<LuaStatement> {
        val self = LuaName("self")
        val key = LuaName("key")
        val value = LuaName("value")
        val isSize = LuaBinaryOperation(LuaBinaryOperator.EQ, key, size)
        val read = buildList {
            add(LuaIf(isSize, LuaBlock(emptyList(), LuaReturn(length(self)))))
            memberKeys[metatable]?.forEach { member ->
                val isMember = LuaBinaryOperation(LuaBinaryOperator.EQ, key, member)
                add(LuaIf(isMember, LuaBlock(emptyList(), LuaReturn(LuaIndex(metatable, key)))))
            }
        }
        val error = LuaCall(LuaBuiltIns.error, listOf(LuaStringLiteral("Array size is read-only".encodeToByteArray())))
        val reject = LuaIf(isSize, LuaBlock(listOf(LuaCallStatement(error))))
        val write = LuaCallStatement(LuaCall(LuaBuiltIns.rawset, listOf(self, key, value)))
        fun slot(name: String) = LuaIndex(metatable, LuaStringLiteral(name.encodeToByteArray()))
        return listOf(
            LuaLocalVariable(metatable, LuaEmptyTable),
            LuaFunctionAssignment(slot("__index"), listOf(self, key), LuaBlock(read)),
            LuaFunctionAssignment(slot("__newindex"), listOf(self, key, value), LuaBlock(listOf(reject, write))),
        )
    }
}
