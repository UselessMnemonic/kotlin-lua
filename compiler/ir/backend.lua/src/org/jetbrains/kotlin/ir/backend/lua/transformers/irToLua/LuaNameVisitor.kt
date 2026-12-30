/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.transformers.irToLua

import org.jetbrains.kotlin.lua.ast.*

internal fun LuaBlock.visitNames(visit: (LuaName) -> Unit) {
    fun read(value: LuaExpression) {
        when (value) {
            is LuaName -> visit(value)
            is LuaIndex -> {
                visit(value.receiver)
                read(value.key)
            }
            is LuaBinaryOperation -> {
                read(value.left)
                read(value.right)
            }
            is LuaUnaryOperation -> read(value.operand)
            is LuaCall -> {
                visit(value.qualifier ?: value.callee)
                value.arguments.forEach(::read)
            }
            is LuaSingleResult -> read(value.call)
            is LuaTableLiteral -> value.elements.forEach(::read)
            else -> Unit
        }
    }
    for (statement in statements) {
        when (statement) {
            is LuaLocalVariable -> {
                visit(statement.name)
                read(statement.initializer)
            }
            is LuaAssignment -> {
                visit(statement.name)
                read(statement.value)
            }
            is LuaMultipleAssignment -> {
                statement.names.forEach(visit)
                read(statement.value)
            }
            is LuaIndexAssignment -> {
                read(statement.target)
                read(statement.value)
            }
            is LuaLocalFunction -> {
                visit(statement.name)
                statement.body.visitNames(visit)
            }
            is LuaFunctionAssignment -> {
                read(statement.target)
                statement.body.visitNames(visit)
            }
            is LuaCallStatement -> read(statement.call)
            is LuaDo -> statement.body.visitNames(visit)
            is LuaIf -> {
                read(statement.condition)
                statement.thenBlock.visitNames(visit)
                statement.elseBlock?.visitNames(visit)
            }
            is LuaWhile -> {
                read(statement.condition)
                statement.body.visitNames(visit)
            }
            is LuaRepeat -> {
                statement.body.visitNames(visit)
                read(statement.until)
            }
            is LuaNumericFor -> {
                read(statement.first)
                read(statement.last)
                statement.step?.let(::read)
                statement.body.visitNames(visit)
            }
            is LuaGenericFor -> {
                read(statement.source)
                statement.body.visitNames(visit)
            }
            LuaBreak -> Unit
        }
    }
    returnStatement?.value?.let(::read)
}
