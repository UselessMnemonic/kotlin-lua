/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.runtime

import org.jetbrains.kotlin.lua.ast.*
import org.jetbrains.kotlin.lua.ast.LuaBinaryOperator.*
import org.jetbrains.kotlin.lua.config.LuaTarget

/** Declare only helpers referenced by this script, in first-use order. */
internal class LuaRuntime(private val target: LuaTarget) {
    private val functions = mutableListOf<LuaStatement>()
    val declarations: List<LuaStatement> get() = functions

    fun unpack(values: LuaName, count: LuaExpression): LuaCall {
        val table = if (target == LuaTarget.LUA_5_3) LuaName("table") else null
        return LuaCall(LuaBuiltIns.unpack, listOf(values, LuaIntegerLiteral(1), count), qualifier = table)
    }

    // Check the executing VM before imports or user initializers. Lua 5.3 permits
    // independent choices of integer and floating-point representations.
    fun checkNumericModel(width: Int): List<LuaStatement> {
        val math = LuaName("math")
        val minimum = LuaIndex(math, LuaStringLiteral("mininteger".encodeToByteArray()))
        val limit = LuaNumberLiteral(Math.scalb(1.0, width - 1))
        val narrow = LuaBinaryOperation(GT, minimum, LuaUnaryOperation(LuaUnaryOperator.NEGATE, limit))
        val invalid = LuaBinaryOperation(OR, LuaBinaryOperation(EQ, minimum, LuaNilLiteral), narrow)
        fun reject(condition: LuaExpression, message: String): LuaIf {
            val error = LuaCall(LuaBuiltIns.error, listOf(LuaStringLiteral(message.encodeToByteArray())))
            return LuaIf(condition, LuaBlock(listOf(LuaCallStatement(error))))
        }
        val one = LuaNumberLiteral(1.0)
        val increment = LuaBinaryOperation(ADD, one, LuaNumberLiteral(Math.ulp(1.0)))
        return listOf(
            reject(invalid, "Kotlin/Lua requires at least $width-bit Lua integers."),
            reject(LuaBinaryOperation(EQ, increment, one), "Kotlin/Lua requires binary64 floating point."),
        )
    }

    // Float32Array rounds on storage in K/JS. Scale the magnitude to units
    // of the last binary32 place (at least 2^-149 for subnormals). Adding
    // 2^52 gives binary64 unit spacing, rounding halfway cases to even.
    val roundFloat: LuaName by lazy {
        val name = LuaName("roundFloat")
        val x = LuaName("x")
        if (target == LuaTarget.LUA_5_3) {
            // Lua 5.3 replaced frexp and ldexp. Unpack also returns the next byte offset.
            val format = LuaStringLiteral("f".encodeToByteArray())
            val string = LuaName("string")
            val packed = LuaCall(LuaName("pack"), listOf(format, x), qualifier = string)
            val unpacked = LuaCall(LuaBuiltIns.unpack, listOf(format, packed), qualifier = string)
            val body = LuaBlock(emptyList(), LuaReturn(LuaSingleResult(unpacked)))
            functions += LuaLocalFunction(name, listOf(x), body)
            return@lazy name
        }
        val magnitude = LuaName("magnitude")
        val step = LuaName("step")
        val rounded = LuaName("rounded")
        val zero = LuaIntegerLiteral(0)
        val one = LuaIntegerLiteral(1)
        val bias = LuaIntegerLiteral(1L shl 52)
        val negative = LuaBinaryOperation(LT, x, zero)
        fun math(function: String, vararg args: LuaExpression) = LuaCall(LuaName(function), args.toList(), qualifier = LuaName("math"))
        fun negate(value: LuaExpression) = LuaUnaryOperation(LuaUnaryOperator.NEGATE, value)
        fun result(value: LuaExpression) = LuaBlock(emptyList(), LuaReturn(value))
        val exponent = LuaCall(LuaBuiltIns.select, listOf(LuaIntegerLiteral(2), math("frexp", magnitude)))
        val scale = math("max", LuaBinaryOperation(SUB, exponent, LuaIntegerLiteral(24)), negate(LuaIntegerLiteral(149)))
        val units = LuaBinaryOperation(DIV, magnitude, step)
        val nearest = LuaBinaryOperation(SUB, LuaBinaryOperation(ADD, units, bias), bias)
        val infinity = LuaBinaryOperation(DIV, one, zero)
        // Halfway between the largest finite binary32 value and 2^128.
        val overflow = LuaNumberLiteral(Float.MAX_VALUE.toDouble() + Math.scalb(1.0, 103))
        val body = LuaBlock(
            listOf(
                LuaIf(LuaBinaryOperation(EQ, x, zero), result(x)),
                LuaIf(LuaBinaryOperation(NEQ, x, x), result(x)),
                LuaLocalVariable(magnitude, math("abs", x)),
                LuaIf(
                    LuaBinaryOperation(GE, magnitude, overflow),
                    LuaBlock(listOf(LuaIf(negative, result(negate(infinity)))), LuaReturn(infinity)),
                ),
                LuaLocalVariable(step, math("ldexp", one, scale)),
                LuaLocalVariable(rounded, LuaBinaryOperation(MUL, nearest, step)),
                LuaIf(negative, result(negate(rounded))),
            ),
            LuaReturn(rounded),
        )
        functions += LuaLocalFunction(name, listOf(x), body)
        name
    }

    // Match Kotlin/JS doubleToInt. Arithmetic consumes only the integral result
    // of modf and converts a truncated negative fraction to positive zero.
    val numberToInt: LuaName by lazy {
        val name = LuaName("numberToInt")
        val value = LuaName("value")
        val zero = LuaIntegerLiteral(0)
        val max = LuaIntegerLiteral(Int.MAX_VALUE.toLong())
        val min = LuaUnaryOperation(LuaUnaryOperator.NEGATE, LuaIntegerLiteral(1L shl 31))
        fun result(number: LuaExpression) = LuaBlock(emptyList(), LuaReturn(number))
        val integral = LuaCall(LuaName("modf"), listOf(value), qualifier = LuaName("math"))
        val body = LuaBlock(
            listOf(
                LuaIf(LuaBinaryOperation(NEQ, value, value), result(zero)),
                LuaIf(LuaBinaryOperation(GT, value, max), result(max)),
                LuaIf(LuaBinaryOperation(LT, value, min), result(min)),
            ),
            LuaReturn(LuaBinaryOperation(ADD, integral, zero)),
        )
        functions += LuaLocalFunction(name, listOf(value), body)
        name
    }

    // Kotlin compareTo orders NaN last and distinguishes signed zeros, unlike IEEE operators.
    val compareNumbers: LuaName by lazy {
        val name = LuaName("compareNumbers")
        val a = LuaName("a")
        val b = LuaName("b")
        val zero = LuaIntegerLiteral(0)
        val one = LuaIntegerLiteral(1)
        val minusOne = LuaUnaryOperation(LuaUnaryOperator.NEGATE, one)
        fun result(value: LuaExpression) = LuaBlock(emptyList(), LuaReturn(value))
        val x = LuaBinaryOperation(DIV, one, a)
        val y = LuaBinaryOperation(DIV, one, b)
        val equal = LuaBlock(
            listOf(
                LuaIf(LuaBinaryOperation(LT, x, y), result(minusOne)),
                LuaIf(LuaBinaryOperation(GT, x, y), result(one)),
            ),
            LuaReturn(zero),
        )
        val body = LuaBlock(
            listOf(
                LuaIf(LuaBinaryOperation(LT, a, b), result(minusOne)),
                LuaIf(LuaBinaryOperation(GT, a, b), result(one)),
                LuaIf(LuaBinaryOperation(EQ, a, b), equal),
                LuaIf(LuaBinaryOperation(EQ, a, a), result(minusOne)),
                LuaIf(LuaBinaryOperation(EQ, b, b), result(one)),
            ),
            LuaReturn(zero),
        )
        functions += LuaLocalFunction(name, listOf(a, b), body)
        name
    }

    // PUC-Lua 5.1 has no bit library. Modulo by twice the current weight
    // isolates the low bits even for negative (two's complement) operands.
    val bitAnd: LuaName by lazy {
        val name = LuaName("bitAnd")
        val a = LuaName("a")
        val b = LuaName("b")
        val result = LuaName("result")
        val weight = LuaName("weight")
        val limit = LuaName("limit")
        fun hasBit(value: LuaName) = LuaBinaryOperation(GE, LuaBinaryOperation(MOD, value, limit), weight)
        val accumulate = LuaAssignment(result, LuaBinaryOperation(ADD, result, weight))
        val step = LuaBlock(listOf(
            LuaLocalVariable(limit, LuaBinaryOperation(MUL, weight, LuaIntegerLiteral(2))),
            LuaIf(LuaBinaryOperation(AND, hasBit(a), hasBit(b)), LuaBlock(listOf(accumulate))),
            LuaAssignment(weight, limit),
        ))
        val body = LuaBlock(
            listOf(
                LuaLocalVariable(result, LuaIntegerLiteral(0)),
                // The final modulus is 2^32. Keep it exact even on 32-bit Lua 5.3 builds.
                LuaLocalVariable(weight, LuaNumberLiteral(1.0)),
                LuaNumericFor(LuaName("_"), LuaIntegerLiteral(1), LuaIntegerLiteral(32), null, step),
            ),
            LuaReturn(result),
        )
        functions += LuaLocalFunction(name, listOf(a, b), body)
        name
    }

    // KL-019: a table can provide hashCode via __index. Read it once and discard extra results.
    val tableHashCode: LuaName by lazy {
        val name = LuaName("tableHashCode")
        val value = LuaName("value")
        val method = LuaName("method")
        fun hasType(input: LuaName, type: String) =
            LuaBinaryOperation(EQ, LuaCall(LuaBuiltIns.type, listOf(input)), LuaStringLiteral(type.encodeToByteArray()))

        val invoke = LuaBlock(emptyList(), LuaReturn(LuaSingleResult(LuaCall(method, listOf(value)))))
        val lookup = LuaBlock(listOf(
            LuaLocalVariable(method, LuaIndex(value, LuaStringLiteral("hashCode".encodeToByteArray()))),
            LuaIf(hasType(method, "function"), invoke),
        ))
        functions += LuaLocalFunction(name, listOf(value), LuaBlock(
            listOf(LuaIf(hasType(value, "table"), lookup)),
            LuaReturn(LuaCall(identityHashCode, listOf(value))),
        ))
        name
    }

    // Both dialects expose the script environment. _G can differ from it in Luau.
    val globals: LuaName by lazy {
        val name = LuaName("globals")
        val environment = if (target == LuaTarget.LUA_5_3) LuaName("_ENV") else LuaCall(LuaName("getfenv"), listOf(LuaIntegerLiteral(1)))
        functions += LuaLocalVariable(name, environment)
        name
    }

    // KL-014 observes the exposed metatable. Neither lookup nor testing may run user code.
    val isFunction: LuaName by lazy {
        val name = LuaName("isFunction")
        val value = LuaName("value")
        val mt = LuaName("mt")
        fun hasType(input: LuaExpression, type: String) =
            LuaBinaryOperation(EQ, LuaCall(LuaBuiltIns.type, listOf(input)), LuaStringLiteral(type.encodeToByteArray()))

        val hook = LuaCall(LuaBuiltIns.rawget, listOf(mt, LuaStringLiteral("__call".encodeToByteArray())))
        val body = LuaBlock(listOf(
            LuaIf(hasType(value, "function"), LuaBlock(emptyList(), LuaReturn(LuaBooleanLiteral(true)))),
            LuaIf(LuaBinaryOperation(EQ, value, LuaNilLiteral), LuaBlock(emptyList(), LuaReturn(LuaBooleanLiteral(false)))),
            LuaLocalVariable(mt, LuaCall(LuaBuiltIns.getmetatable, listOf(value))),
        ), LuaReturn(LuaBinaryOperation(AND, hasType(mt, "table"), hasType(hook, "function"))))
        functions += LuaLocalFunction(name, listOf(value), body)
        name
    }

    // The virtual Kotlin method returns String. The VM requires native bytes.
    val toStringDispatcher: LuaName by lazy {
        val name = LuaName("toStringDispatcher")
        val self = LuaName("self")
        val result = LuaCall(self, emptyList(), LuaName("toString"))
        val bytes = LuaCall(LuaName("tostring"), listOf(result))
        functions += LuaLocalFunction(name, listOf(self), LuaBlock(emptyList(), LuaReturn(bytes)))
        name
    }

    // Lua 5.1 requires identical __eq functions for both operands.
    val equalsDispatcher: LuaName by lazy {
        val name = LuaName("equalsDispatcher")
        val self = LuaName("self")
        val other = LuaName("other")
        val dispatch = LuaCall(self, listOf(other), LuaName("equals"))
        functions += LuaLocalFunction(name, listOf(self, other), LuaBlock(emptyList(), LuaReturn(dispatch)))
        name
    }

    // One metatable for all materialized references. Tail-call the IR adapter so a dynamic
    // result keeps its full arity. Plain lambdas never enter this path.
    val callableMT: LuaName by lazy {
        val mt = LuaName("KCallableReferenceMT")
        val self = LuaName("self")
        val adapter = LuaName("adapter")
        val invoke = LuaCall(adapter, listOf(LuaVararg))
        functions += LuaLocalVariable(mt, LuaEmptyTable)
        functions += LuaIndexAssignment(LuaIndex(mt, LuaStringLiteral("__index".encodeToByteArray())), mt)
        functions += LuaIndexAssignment(LuaIndex(mt, LuaStringLiteral("__eq".encodeToByteArray())), equalsDispatcher)
        functions += LuaFunctionAssignment(
            LuaIndex(mt, LuaStringLiteral("__call".encodeToByteArray())), listOf(self),
            LuaBlock(listOf(LuaLocalVariable(adapter, LuaIndex(self, LuaIntegerLiteral(3)))), LuaReturn(invoke)), isVararg = true,
        )
        mt
    }

    // Delegation metadata implements KProperty without being invokable as a getter.
    val delegateMT: LuaName by lazy {
        LuaName("delegateMT").also { functions += LuaLocalVariable(it, LuaEmptyTable) }
    }

    fun delegateToken(name: String): LuaCall {
        val fields = LuaTableLiteral(listOf(LuaStringLiteral(name.encodeToByteArray())))
        return LuaCall(LuaBuiltIns.setmetatable, listOf(fields, delegateMT))
    }

    private val weakKeys: LuaName by lazy {
        val mode = LuaName("weakKeys")
        functions += LuaLocalVariable(mode, LuaEmptyTable)
        functions += LuaIndexAssignment(LuaIndex(mode, LuaStringLiteral("__mode".encodeToByteArray())), LuaStringLiteral("k".encodeToByteArray()))
        mode
    }

    // Weak keys keep an identity hash stable without retaining its owner.
    val identityHashCode: LuaName by lazy {
        val name = LuaName("identityHashCode")
        val hashes = LuaName("hashes")
        val next = LuaName("nextHash")
        val value = LuaName("value")
        val hash = LuaName("hash")
        val slot = LuaIndex(hashes, value)
        functions += LuaLocalVariable(hashes, LuaCall(LuaBuiltIns.setmetatable, listOf(LuaEmptyTable, weakKeys)))
        functions += LuaLocalVariable(next, LuaIntegerLiteral(0))
        val assign = LuaBlock(listOf(
            LuaAssignment(next, LuaBinaryOperation(MOD, LuaBinaryOperation(ADD, next, LuaIntegerLiteral(1)), LuaIntegerLiteral(1L shl 31))),
            LuaAssignment(hash, next),
            LuaIndexAssignment(slot, hash),
        ))
        functions += LuaLocalFunction(name, listOf(value), LuaBlock(listOf(
            LuaLocalVariable(hash, slot),
            LuaIf(LuaBinaryOperation(EQ, hash, LuaNilLiteral), assign),
        ), LuaReturn(hash)))
        name
    }

    val objectToString: LuaName by lazy {
        val name = LuaName("objectToString")
        val value = LuaName("value")
        val identity = LuaCall(identityHashCode, listOf(value))
        val text = LuaBinaryOperation(CONCAT, LuaStringLiteral("Object@".encodeToByteArray()), identity)
        functions += LuaLocalFunction(name, listOf(value), LuaBlock(emptyList(), LuaReturn(text)))
        name
    }

    // Native tostring uses VM-specific spellings such as inf and -nan.
    val floatingToString: LuaName by lazy {
        val name = LuaName("floatingToString")
        val value = LuaName("value")
        val infinity = LuaIndex(LuaName("math"), LuaStringLiteral("huge".encodeToByteArray()))
        fun special(condition: LuaExpression, text: String) =
            LuaIf(condition, LuaBlock(emptyList(), LuaReturn(LuaStringLiteral(text.encodeToByteArray()))))
        val body = LuaBlock(
            listOf(
                special(LuaBinaryOperation(NEQ, value, value), "NaN"),
                special(LuaBinaryOperation(EQ, value, infinity), "Infinity"),
                special(LuaBinaryOperation(EQ, value, LuaUnaryOperation(LuaUnaryOperator.NEGATE, infinity)), "-Infinity"),
            ),
            LuaReturn(LuaCall(LuaName("tostring"), listOf(value))),
        )
        functions += LuaLocalFunction(name, listOf(value), body)
        name
    }

    val nullableToString: LuaName by lazy {
        val name = LuaName("nullableToString")
        val value = LuaName("value")
        // Keep Kotlin overrides in Kotlin text. Only foreign or default
        // renderings need decoding, and native printing can use their bytes.
        val lookup = LuaName("lookup")
        val decode = LuaName("decode")
        val method = LuaName("method")
        val raw = LuaName("raw")
        val slot = LuaCall(lookup, listOf(value, LuaStringLiteral("toString".encodeToByteArray())))
        val overridden = LuaBinaryOperation(AND, method, LuaBinaryOperation(NEQ, method, objectToString))
        val absent = LuaBinaryOperation(EQ, value, LuaNilLiteral)
        val text = LuaBinaryOperation(AND, absent, LuaStringLiteral("null".encodeToByteArray()))
        val isNumber = LuaBinaryOperation(EQ, LuaCall(LuaBuiltIns.type, listOf(value)), LuaStringLiteral("number".encodeToByteArray()))
        val number = LuaBinaryOperation(AND, isNumber, LuaCall(floatingToString, listOf(value)))
        val bytes = LuaBinaryOperation(OR, number, LuaCall(LuaName("tostring"), listOf(value)))
        val body = LuaBlock(
            listOf(
                LuaLocalVariable(method, LuaBinaryOperation(AND, lookup, slot)),
                LuaIf(overridden, LuaBlock(emptyList(), LuaReturn(LuaCall(method, listOf(value))))),
                LuaLocalVariable(raw, LuaBinaryOperation(OR, text, bytes)),
                LuaIf(decode, LuaBlock(emptyList(), LuaReturn(LuaCall(decode, listOf(raw))))),
            ),
            LuaReturn(raw),
        )
        functions += LuaLocalFunction(name, listOf(value, lookup, decode), body)
        name
    }

    val isInstance: LuaName by lazy {
        val name = LuaName("isInstance")
        val value = LuaName("value")
        val target = LuaName("target")
        val key = LuaName("mtKey")
        val klass = LuaName("class")
        fun isTable(x: LuaName) = LuaBinaryOperation(
            EQ, LuaCall(LuaBuiltIns.type, listOf(x)), LuaStringLiteral("table".encodeToByteArray())
        )

        // Check the protected class before indexing the receiver. Ordinary foreign tables
        // can implement arbitrary __index hooks. Visible class identity alone is insufficient.
        val check = listOf<LuaExpression>(
            isTable(value),
            isTable(klass),
            LuaBinaryOperation(NEQ, LuaCall(LuaBuiltIns.rawget, listOf(klass, key)), LuaNilLiteral),
            LuaBinaryOperation(EQ, LuaIndex(value, target), LuaBooleanLiteral(true)),
        ).reduce { left, right -> LuaBinaryOperation(AND, left, right) }
        val body = LuaBlock(
            listOf(LuaLocalVariable(klass, LuaCall(LuaBuiltIns.getmetatable, listOf(value)))),
            LuaReturn(check),
        )
        functions += LuaLocalFunction(name, listOf(value, target, key), body)
        name
    }
}
