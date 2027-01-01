/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.lua.ast

import org.jetbrains.kotlin.lua.config.LuaTarget

class LuaPrinter @JvmOverloads constructor(private val target: LuaTarget, private val bindings: LuaBindings? = null) {
    private fun reference(name: LuaName): String = bindings?.get(name) ?: name.identifier

    fun print(expression: LuaExpression): String = buildString { appendExpression(expression) }

    fun print(block: LuaBlock): String = buildString { appendBlock(block, "") }

    private fun LuaStatement.localName(): LuaName? {
        val name = when (this) {
            is LuaLocalVariable -> name
            is LuaLocalFunction if !forwardDeclared -> name
            else -> return null
        }
        return name.takeIf { bindings?.get(it) == null }
    }

    // Nested scopes share the function's local limit. Only declarations preceding
    // a block are live on entry, and sibling blocks reuse the same slots.
    private fun LuaBlock.exceedsLocalLimit(outer: Int): Boolean {
        var active = outer
        if (active > MAX_LOCALS) return true
        for (statement in statements) {
            when (statement) {
                is LuaIf -> if (statement.thenBlock.exceedsLocalLimit(active) ||
                    statement.elseBlock?.exceedsLocalLimit(active) == true
                ) return true
                is LuaDo -> if (statement.body.exceedsLocalLimit(active)) return true
                is LuaWhile -> if (statement.body.exceedsLocalLimit(active)) return true
                is LuaRepeat -> if (statement.body.exceedsLocalLimit(active)) return true
                // Lua reserves three control variables in addition to the visible loop variables.
                is LuaNumericFor -> if (statement.body.exceedsLocalLimit(active + 4)) return true
                is LuaGenericFor -> if (statement.body.exceedsLocalLimit(active + 3 + statement.names.size)) return true
                else -> if (statement.localName() != null) active++
            }
            if (active > MAX_LOCALS) return true
        }
        return false
    }

    private fun StringBuilder.appendFunctionBody(parameters: List<LuaName>, isVararg: Boolean, body: LuaBlock, indent: String) {
        if (body.exceedsLocalLimit(parameters.size)) {
            val locals = body.statements.mapNotNull { it.localName() }
            // Keep a single activation. A fixed signature can receive its positional
            // arguments through {...}, including holes. An existing vararg function
            // must keep its named prefix so its own ... still denotes just the tail.
            val slots = LuaBindings(bindings)
            val frame = LuaName("localFrame${slots.depth}")
            slots.bind(frame, locals)
            val pack = !isVararg && parameters.isNotEmpty()
            if (pack) slots.bindParameters(frame, parameters)
            val init = if (pack) LuaTableLiteral(listOf(LuaVararg)) else LuaEmptyTable
            val block = body.copy(statements = listOf(LuaLocalVariable(frame, init)) + body.statements)
            with(LuaPrinter(target, slots)) {
                appendFunction(if (pack) emptyList() else parameters, isVararg || pack, block, indent)
            }
            return
        }
        appendFunction(parameters, isVararg, body, indent)
    }

    private fun StringBuilder.appendFunction(parameters: List<LuaName>, isVararg: Boolean, body: LuaBlock, indent: String) {
        parameters.joinTo(this, prefix = "(") { it.identifier }
        if (isVararg) {
            if (parameters.isNotEmpty()) append(", ")
            append("...")
        }
        append(")\n")
        appendBlock(body, "$indent    ")
        append(indent).append("end")
    }

    private fun StringBuilder.appendBlock(block: LuaBlock, indent: String) {
        for (statement in block.statements) {
            append(indent)
            when (statement) {
                is LuaLocalFunction -> {
                    if (!statement.forwardDeclared && bindings?.get(statement.name) == null) append("local ")
                    append("function ").append(reference(statement.name))
                    appendFunctionBody(statement.parameters, statement.isVararg, statement.body, indent)
                }
                is LuaFunctionAssignment -> {
                    appendExpression(statement.target)
                    append(" = function")
                    appendFunctionBody(statement.parameters, statement.isVararg, statement.body, indent)
                }
                is LuaLocalVariable -> {
                    if (bindings?.get(statement.name) == null) append("local ")
                    append(reference(statement.name)).append(" = ")
                    appendExpression(statement.initializer)
                }
                is LuaCallStatement -> appendExpression(statement.call)
                is LuaNumericFor -> {
                    append("for ").append(statement.name.identifier).append(" = ")
                    appendExpression(statement.first)
                    append(", ")
                    appendExpression(statement.last)
                    statement.step?.let {
                        append(", ")
                        appendExpression(it)
                    }
                    append(" do\n")
                    appendBlock(statement.body, "$indent    ")
                    append(indent).append("end")
                }
                is LuaGenericFor -> {
                    statement.names.joinTo(this, prefix = "for ", postfix = " in ") { it.identifier }
                    appendExpression(statement.source)
                    append(" do\n")
                    appendBlock(statement.body, "$indent    ")
                    append(indent).append("end")
                }
                is LuaDo -> {
                    append("do\n")
                    appendBlock(statement.body, "$indent    ")
                    append(indent).append("end")
                }
                is LuaWhile -> {
                    append("while ")
                    appendExpression(statement.condition)
                    append(" do\n")
                    appendBlock(statement.body, "$indent    ")
                    append(indent).append("end")
                }
                is LuaRepeat -> {
                    append("repeat\n")
                    appendBlock(statement.body, "$indent    ")
                    append(indent).append("until ")
                    appendExpression(statement.until)
                }
                LuaBreak -> append("break")
                is LuaAssignment -> {
                    append(reference(statement.name)).append(" = ")
                    appendExpression(statement.value)
                }
                is LuaIndexAssignment -> {
                    appendExpression(statement.target)
                    append(" = ")
                    appendExpression(statement.value)
                }
                is LuaMultipleAssignment -> {
                    statement.names.joinTo(this, postfix = " = ", transform = ::reference)
                    appendExpression(statement.value)
                }
                is LuaIf -> {
                    append("if ")
                    appendExpression(statement.condition)
                    append(" then\n")
                    appendBlock(statement.thenBlock, "$indent    ")
                    statement.elseBlock?.let {
                        append(indent).append("else\n")
                        appendBlock(it, "$indent    ")
                    }
                    append(indent).append("end")
                }
            }
            append('\n')
        }
        block.returnStatement?.let { statement ->
            append(indent).append("return")
            statement.value?.let {
                append(' ')
                appendExpression(it)
            }
            append('\n')
        }
    }

    private fun StringBuilder.appendString(bytes: ByteArray) {
        append('"')
        for (byte in bytes) {
            val value = byte.toInt() and 0xff
            when (value) {
                34, 92 -> append('\\').append(value.toChar())
                in 32..126 -> append(value.toChar())
                // A following decimal digit must never extend the escape.
                else -> append('\\').append(value.toString().padStart(3, '0'))
            }
        }
        append('"')
    }

    private fun StringBuilder.appendExpression(expression: LuaExpression, minimum: Int = 0) {
        when (expression) {
            is LuaName -> append(reference(expression))
            is LuaStringLiteral -> appendString(expression.bytes)
            is LuaBooleanLiteral -> append(expression.value)
            LuaNilLiteral -> append("nil")
            LuaEmptyTable -> append("{}")
            is LuaTableLiteral -> {
                append('{')
                expression.elements.forEachIndexed { index, value ->
                    if (index != 0) append(", ")
                    appendExpression(value)
                }
                append('}')
            }
            LuaVararg -> append("...")
            is LuaIndex -> {
                append(reference(expression.receiver)).append('[')
                appendExpression(expression.key)
                append(']')
            }
            is LuaCall -> {
                expression.qualifier?.let { append(reference(it)).append('.') }
                append(if (expression.qualifier == null) reference(expression.callee) else expression.callee.identifier)
                expression.method?.let { append(':').append(it.identifier) }
                append('(')
                expression.arguments.forEachIndexed { index, argument ->
                    if (index > 0) append(", ")
                    appendExpression(argument)
                }
                append(')')
            }
            is LuaSingleResult -> {
                append('(')
                appendExpression(expression.call)
                append(')')
            }
            is LuaUnaryOperation -> {
                val wrap = minimum > UNARY_PRECEDENCE
                if (wrap) append('(')
                // Separate nested minus tokens to avoid starting a Lua comment.
                append(expression.operator.token).append(' ')
                appendExpression(expression.operand, UNARY_PRECEDENCE)
                if (wrap) append(')')
            }
            is LuaNumberLiteral -> append(expression.value)
            is LuaIntegerLiteral -> append(expression.value)
            is LuaBinaryOperation -> {
                val op = expression.operator
                require(op != LuaBinaryOperator.FLOOR_DIV || target != LuaTarget.LUA_5_1) { "Floor division requires Luau or Lua 5.3" }
                val wrap = op.precedence < minimum
                if (wrap) append('(')
                appendExpression(expression.left, op.precedence + if (op.rightAssociative) 1 else 0)
                append(' ').append(op.token).append(' ')
                appendExpression(expression.right, op.precedence + if (op.rightAssociative) 0 else 1)
                if (wrap) append(')')
            }
        }
    }

    private companion object {
        const val MAX_LOCALS = 200
        const val UNARY_PRECEDENCE = 7
    }
}
