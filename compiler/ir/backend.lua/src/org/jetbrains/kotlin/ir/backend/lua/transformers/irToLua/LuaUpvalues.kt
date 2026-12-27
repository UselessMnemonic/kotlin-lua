/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.transformers.irToLua

import org.jetbrains.kotlin.lua.ast.*
import org.jetbrains.kotlin.lua.config.LuaTarget
import java.util.IdentityHashMap

/** Lua 5.1 counts a reference in a nested function against every intervening closure. */
internal class LuaUpvalues(target: LuaTarget, private val spilled: MutableSet<LuaName>) {
    private val limit = when (target) {
        LuaTarget.LUA_5_1 -> 60
        LuaTarget.LUAU -> 200
    }
    private val owners = IdentityHashMap<LuaName, Int>()
    private val captures = mutableListOf<MutableSet<LuaName>>()

    private fun declare(name: LuaName) {
        owners[name] = captures.size
    }

    private fun use(name: LuaName) {
        val owner = owners[name] ?: return // Global
        for (depth in owner until captures.size) captures[depth].add(name)
    }

    private fun function(parameters: List<LuaName>, body: LuaBlock) {
        captures.add(linkedSetOf())
        parameters.forEach(::declare)
        visit(body)
        val upvalues = captures.removeAt(captures.lastIndex)
        if (upvalues.size <= limit) return

        // Each spilled slot is accessed through the same captured table. Moving
        // further bindings into it cannot increase an earlier closure's count.
        val direct = upvalues.filterNot { it in spilled }
        val excess = direct.size + 1 - limit
        if (excess <= 0) return
        val candidates = direct.filter { owners[it] == 0 }
        // Best effort only. Leave lexical captures and control flow intact even
        // when sharing every chunk binding cannot satisfy the target VM.
        spilled.addAll(candidates.takeLast(excess))
    }

    fun visit(block: LuaBlock) {
        for (statement in block.statements) {
            when (statement) {
                is LuaLocalVariable -> {
                    visit(statement.initializer)
                    declare(statement.name)
                }
                is LuaLocalFunction -> {
                    if (statement.forwardDeclared) use(statement.name) else declare(statement.name)
                    function(statement.parameters, statement.body)
                }
                is LuaFunctionAssignment -> {
                    visit(statement.target)
                    function(statement.parameters, statement.body)
                }
                is LuaAssignment -> {
                    use(statement.name)
                    visit(statement.value)
                }
                is LuaIndexAssignment -> {
                    visit(statement.target)
                    visit(statement.value)
                }
                is LuaMultipleAssignment -> {
                    statement.names.forEach(::use)
                    visit(statement.value)
                }
                is LuaCallStatement -> visit(statement.call)
                is LuaIf -> {
                    visit(statement.condition)
                    visit(statement.thenBlock)
                    statement.elseBlock?.let(::visit)
                }
                is LuaNumericFor -> {
                    visit(statement.first)
                    visit(statement.last)
                    statement.step?.let(::visit)
                    declare(statement.name)
                    visit(statement.body)
                }
                is LuaGenericFor -> {
                    visit(statement.source)
                    statement.names.forEach(::declare)
                    visit(statement.body)
                }
                is LuaDo -> visit(statement.body)
                is LuaWhile -> {
                    visit(statement.condition)
                    visit(statement.body)
                }
                is LuaRepeat -> {
                    visit(statement.body)
                    visit(statement.until)
                }
                LuaBreak -> Unit
            }
        }
        block.returnStatement?.value?.let(::visit)
    }

    private fun visit(expression: LuaExpression) {
        when (expression) {
            is LuaName -> use(expression)
            is LuaIndex -> {
                use(expression.receiver)
                visit(expression.key)
            }
            is LuaCall -> {
                use(expression.qualifier ?: expression.callee)
                expression.arguments.forEach(::visit)
            }
            is LuaSingleResult -> visit(expression.call)
            is LuaTableLiteral -> expression.elements.forEach(::visit)
            is LuaUnaryOperation -> visit(expression.operand)
            is LuaBinaryOperation -> {
                visit(expression.left)
                visit(expression.right)
            }
            is LuaIntegerLiteral, is LuaNumberLiteral, is LuaBooleanLiteral, is LuaStringLiteral,
            LuaNilLiteral, LuaEmptyTable, LuaVararg -> Unit
        }
    }
}
