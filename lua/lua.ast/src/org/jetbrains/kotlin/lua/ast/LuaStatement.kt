/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.lua.ast

sealed interface LuaStatement

data class LuaBlock(val statements: List<LuaStatement>, val returnStatement: LuaReturn? = null)

data class LuaReturn(val value: LuaExpression? = null)

data class LuaLocalFunction(
    val name: LuaName,
    val parameters: List<LuaName>,
    val body: LuaBlock,
    val forwardDeclared: Boolean = false,
    val isVararg: Boolean = false,
) : LuaStatement

data class LuaLocalVariable(val name: LuaName, val initializer: LuaExpression) : LuaStatement

data class LuaCallStatement(val call: LuaCall) : LuaStatement

data class LuaAssignment(val name: LuaName, val value: LuaExpression) : LuaStatement

data class LuaIndexAssignment(val target: LuaIndex, val value: LuaExpression) : LuaStatement

data class LuaMultipleAssignment(val names: List<LuaName>, val value: LuaExpression) : LuaStatement

data class LuaIf(val condition: LuaExpression, val thenBlock: LuaBlock, val elseBlock: LuaBlock? = null) : LuaStatement

data class LuaNumericFor(
    val name: LuaName,
    val first: LuaExpression,
    val last: LuaExpression,
    val step: LuaExpression?,
    val body: LuaBlock,
) : LuaStatement

data class LuaGenericFor(val names: List<LuaName>, val source: LuaExpression, val body: LuaBlock) : LuaStatement {
    init {
        require(names.isNotEmpty())
    }
}

data class LuaDo(val body: LuaBlock) : LuaStatement

data class LuaWhile(val condition: LuaExpression, val body: LuaBlock) : LuaStatement

data class LuaRepeat(val body: LuaBlock, val until: LuaExpression) : LuaStatement

object LuaBreak : LuaStatement

data class LuaFunctionAssignment(
    val target: LuaIndex,
    val parameters: List<LuaName>,
    val body: LuaBlock,
    val isVararg: Boolean = false,
) : LuaStatement
