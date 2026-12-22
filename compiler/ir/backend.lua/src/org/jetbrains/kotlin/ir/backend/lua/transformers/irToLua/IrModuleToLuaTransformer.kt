/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.transformers.irToLua

import org.jetbrains.kotlin.ir.declarations.*
import org.jetbrains.kotlin.ir.expressions.*
import org.jetbrains.kotlin.ir.symbols.IrSimpleFunctionSymbol
import org.jetbrains.kotlin.ir.symbols.IrValueSymbol
import org.jetbrains.kotlin.ir.symbols.UnsafeDuringIrConstructionAPI
import org.jetbrains.kotlin.ir.types.isInt
import org.jetbrains.kotlin.ir.types.isString
import org.jetbrains.kotlin.ir.types.isUnit
import org.jetbrains.kotlin.ir.util.fqNameWhenAvailable
import org.jetbrains.kotlin.lua.ast.*
import org.jetbrains.kotlin.lua.ast.LuaBinaryOperator.*
import org.jetbrains.kotlin.lua.config.LuaTarget

class LuaCodegenException(message: String) : Exception(message)

fun generateLuaScript(module: IrModuleFragment, target: LuaTarget): String =
    LuaPrinter(target).print(IrModuleToLuaTransformer().translate(module))

@OptIn(UnsafeDuringIrConstructionAPI::class)
private class IrModuleToLuaTransformer {
    private val names = mutableMapOf<IrSimpleFunctionSymbol, LuaName>()
    private val emitted = mutableSetOf<IrSimpleFunctionSymbol>()
    private val visiting = mutableSetOf<IrSimpleFunctionSymbol>()
    private val statements = mutableListOf<LuaStatement>()

    fun translate(module: IrModuleFragment): LuaBlock {
        val functions = module.files.flatMap { file ->
            file.declarations.map { it as? IrSimpleFunction ?: unsupported("declaration in ${file.fileEntry.name}") }
        }
        val main = functions.singleOrNull { it.name.asString() == "main" && it.parameters.isEmpty() && it.returnType.isUnit() }
            ?: throw LuaCodegenException("Expected a single parameterless fun main() returning Unit")
        // TODO: Lift the shared Lua 5.1 limit when functions no longer occupy one local each.
        if (functions.size > 200) {
            throw LuaCodegenException("Kotlin/Lua supports at most 200 top-level functions including main, found ${functions.size}")
        }
        functions.forEachIndexed { index, function -> names[function.symbol] = LuaName("f$index") }
        for (function in functions) emit(function, function === main)
        statements += LuaCallStatement(LuaCall(names.getValue(main.symbol), emptyList()))
        return LuaBlock(statements)
    }

    // Local functions must be declared before any caller that captures them.
    private fun emit(function: IrSimpleFunction, entry: Boolean) {
        val symbol = function.symbol
        if (symbol in emitted) return
        if (!visiting.add(symbol)) unsupported("recursive call to ${function.name}")
        val supportedResult = entry || function.returnType.isInt() || function.returnType.isString()
        if (function.isSuspend || function.typeParameters.isNotEmpty() || !supportedResult) {
            unsupported("function signature of ${function.name}")
        }
        val parameters = linkedMapOf<IrValueSymbol, LuaName>()
        function.parameters.forEachIndexed { index, parameter ->
            if (parameter.kind != IrParameterKind.Regular || !parameter.type.isInt() || parameter.defaultValue != null) {
                unsupported("parameter of ${function.name}")
            }
            parameters[parameter.symbol] = LuaName("p$index")
        }
        val body = (function.body as? IrBlockBody)?.statements ?: unsupported("body of ${function.name}")
        val block = if (entry) {
            LuaBlock(body.map { statement ->
                val callExpression = if (statement is IrReturn && body.size == 1 && statement.returnTargetSymbol == symbol) {
                    statement.value
                } else {
                    statement
                }
                val call = callExpression as? IrCall ?: unsupported("statement in main")
                if (call.symbol in names || call.symbol.owner.fqNameWhenAvailable?.asString() != "kotlin.io.println") {
                    unsupported("call to ${call.symbol.owner.name} in main")
                }
                val value = call.arguments.singleOrNull() ?: unsupported("println argument list")
                LuaCallStatement(LuaCall(LuaName("print"), listOf(expression(value, parameters))))
            })
        } else {
            val result = body.singleOrNull() as? IrReturn ?: unsupported("body of ${function.name}")
            LuaBlock(emptyList(), expression(result.value, parameters))
        }
        statements += LuaLocalFunction(names.getValue(symbol), parameters.values.toList(), block)
        visiting.remove(symbol)
        emitted.add(symbol)
    }

    private fun expression(value: IrExpression, parameters: Map<IrValueSymbol, LuaName>): LuaExpression {
        if (!value.type.isInt() && !value.type.isString()) unsupported("expression type other than Int or String")
        return when (value) {
            is IrConst -> {
                if (value.type.isString()) {
                    val literal = value.value as String
                    if (literal.any { it.code > 127 }) unsupported("non-ASCII string literal")
                    return LuaStringLiteral(literal.encodeToByteArray())
                }
                val number = (value.value as Int).toLong()
                if (number < 0) LuaUnaryOperation(LuaUnaryOperator.NEGATE, LuaIntegerLiteral(-number))
                else LuaIntegerLiteral(number)
            }
            is IrGetValue -> parameters[value.symbol] ?: unsupported("non-parameter reference")
            is IrCall -> {
                val callee = value.symbol.owner
                val name = names[value.symbol]
                val arguments = value.arguments.map { expression(it ?: unsupported("omitted argument"), parameters) }
                if (name != null) {
                    emit(callee, entry = false)
                    return LuaCall(name, arguments)
                }
                val operator = when (callee.fqNameWhenAvailable?.asString()) {
                    "kotlin.Int.minus" -> SUB
                    "kotlin.Int.plus" -> ADD
                    else -> unsupported("call to ${callee.name}")
                }
                // Both operations are exact in binary64 before signed 32-bit normalization.
                val raw = LuaBinaryOperation(operator, arguments[0], arguments[1])
                val bias = LuaIntegerLiteral(1L shl 31)
                val shifted = LuaBinaryOperation(ADD, raw, bias)
                LuaBinaryOperation(SUB, LuaBinaryOperation(MOD, shifted, LuaIntegerLiteral(1L shl 32)), bias)
            }
            else -> unsupported("expression ${value::class.simpleName}")
        }
    }

    private fun unsupported(feature: String): Nothing = throw LuaCodegenException("Unsupported Kotlin/Lua $feature")
}
