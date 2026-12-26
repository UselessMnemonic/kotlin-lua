/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.runtime

import org.jetbrains.kotlin.lua.ast.*

/** Kotlin function objects carry their arity. Native callability alone proves neither identity nor arity. */
internal class LuaFunctionRuntime {
    private val metatable = LuaName("functionMT")
    private val bodyKey = LuaName("invokeKey")
    private val arityKey = LuaName("arityKey")
    private var used = false

    fun initialize(value: LuaName, parameters: List<LuaName>, body: LuaBlock): List<LuaStatement> {
        used = true
        return listOf(
            LuaFunctionAssignment(LuaIndex(value, bodyKey), parameters, body),
            LuaIndexAssignment(LuaIndex(value, arityKey), LuaIntegerLiteral(parameters.size.toLong())),
            LuaCallStatement(LuaCall(LuaBuiltIns.setmetatable, listOf(value, metatable))),
        )
    }

    fun instanceCheck(value: LuaName, arity: Int?): LuaExpression {
        used = true
        val isTable = LuaBinaryOperation(
            LuaBinaryOperator.EQ, LuaCall(LuaBuiltIns.type, listOf(value)), LuaStringLiteral("table".encodeToByteArray())
        )
        val actual = LuaCall(LuaBuiltIns.rawget, listOf(value, arityKey))
        val matches = if (arity == null) LuaBinaryOperation(LuaBinaryOperator.NEQ, actual, LuaNilLiteral)
        else LuaBinaryOperation(LuaBinaryOperator.EQ, actual, LuaIntegerLiteral(arity.toLong()))
        return LuaBinaryOperation(LuaBinaryOperator.AND, isTable, matches)
    }

    fun declarations(): List<LuaStatement> {
        if (!used) return emptyList()
        val self = LuaName("self")
        val invoke = LuaName("invoke")
        val dispatch = LuaBlock(
            listOf(LuaLocalVariable(invoke, LuaIndex(self, bodyKey))),
            LuaReturn(LuaCall(invoke, listOf(LuaVararg))),
        )
        fun slot(key: String) = LuaIndex(metatable, LuaStringLiteral(key.encodeToByteArray()))
        return listOf(
            LuaLocalVariable(bodyKey, LuaEmptyTable),
            LuaLocalVariable(arityKey, LuaEmptyTable),
            LuaLocalVariable(metatable, LuaEmptyTable),
            LuaIndexAssignment(slot("__metatable"), LuaBooleanLiteral(false)),
            LuaFunctionAssignment(slot("__call"), listOf(self), dispatch, isVararg = true),
        )
    }
}
