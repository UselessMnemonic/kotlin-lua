/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.lua.ast

import org.jetbrains.kotlin.lua.ast.LuaBinaryOperator.*
import org.jetbrains.kotlin.lua.config.LuaTarget
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class LuaPrinterTest {
    @Test
    fun qualifiesOnlyReferencesToTheStoredBinding() {
        val f = LuaName("f")
        val arg = LuaName("arg")
        val other = LuaName("other")
        val bindings = LuaBindings(LuaName("chunk"), listOf(f))
        val block = LuaBlock(listOf(
            LuaLocalVariable(f, LuaNilLiteral),
            LuaLocalFunction(f, listOf(arg), LuaBlock(emptyList(), LuaReturn(LuaCall(f, listOf(arg)))), forwardDeclared = true),
            LuaAssignment(f, LuaCall(other, listOf(f), method = LuaName("f"))),
            LuaLocalFunction(other, listOf(LuaName("f")), LuaBlock(emptyList(), LuaReturn(LuaName("f")))),
        ), LuaReturn(LuaIndex(f, LuaIntegerLiteral(1))))
        val expected = """
            chunk.f = nil
            function chunk.f(arg)
                return chunk.f(arg)
            end
            chunk.f = other:f(chunk.f)
            local function other(f)
                return f
            end
            return chunk.f[1]
        """.trimIndent() + "\n"
        for (target in LuaTarget.entries) {
            assertEquals(expected, LuaPrinter(target, bindings).print(block))
        }
    }

    @Test
    fun printsFiniteNumbersWithRoundTripPrecision() {
        for (target in LuaTarget.entries) {
            val printer = LuaPrinter(target)
            for (value in listOf(0.0, Double.MIN_VALUE, 0.1, 1.0000000000000002, Double.MAX_VALUE)) {
                assertEquals(value, printer.print(LuaNumberLiteral(value)).toDouble())
            }
        }
        for (value in listOf(-0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY)) {
            assertFailsWith<IllegalArgumentException> { LuaNumberLiteral(value) }
        }
    }

    @Test
    fun printsSharedMethodAndReceiverCall() {
        val receiver = LuaName("self")
        val key = LuaStringLiteral("read".encodeToByteArray())
        val body = LuaBlock(emptyList(), LuaReturn(LuaIndex(receiver, LuaStringLiteral("value".encodeToByteArray()))))
        val method = LuaFunctionAssignment(LuaIndex(LuaName("mt"), key), listOf(receiver), body)
        val call = LuaCall(LuaName("item"), emptyList(), LuaName("read"))
        val expected = """
            mt["read"] = function(self)
                return self["value"]
            end
            return item:read()
        """.trimIndent() + "\n"
        for (target in LuaTarget.entries) {
            assertEquals(expected, LuaPrinter(target).print(LuaBlock(listOf(method), LuaReturn(call))))
        }
    }

    @Test
    fun definesForwardDeclaredFunctionWithoutShadowing() {
        val name = LuaName("f")
        val declaration = LuaLocalVariable(name, LuaNilLiteral)
        val body = LuaBlock(emptyList(), LuaReturn())
        val definition = LuaLocalFunction(name, emptyList(), body, forwardDeclared = true)
        val expected = """
            local f = nil
            function f()
                return
            end
        """.trimIndent() + "\n"
        for (target in LuaTarget.entries) {
            assertEquals(expected, LuaPrinter(target).print(LuaBlock(listOf(declaration, definition))))
        }
    }

    @Test
    fun printsNumericLoops() {
        val one = LuaIntegerLiteral(1)
        val ten = LuaIntegerLiteral(10)
        val body = LuaBlock(listOf(LuaBreak))
        val up = LuaNumericFor(LuaName("i"), one, ten, null, body)
        val down = LuaNumericFor(LuaName("j"), ten, one, LuaUnaryOperation(LuaUnaryOperator.NEGATE, one), body)
        val expected = """
            for i = 1, 10 do
                break
            end
            for j = 10, 1, - 1 do
                break
            end
        """.trimIndent() + "\n"
        for (target in LuaTarget.entries) {
            assertEquals(expected, LuaPrinter(target).print(LuaBlock(listOf(up, down))))
        }
    }

    @Test
    fun printsNestedLoops() {
        val done = LuaName("done")
        val repeat = LuaRepeat(LuaBlock(listOf(LuaBreak)), done)
        val loop = LuaWhile(LuaUnaryOperation(LuaUnaryOperator.NOT, done), LuaBlock(listOf(repeat)))
        val expected = """
            while not done do
                repeat
                    break
                until done
            end
        """.trimIndent() + "\n"
        for (target in LuaTarget.entries) {
            assertEquals(expected, LuaPrinter(target).print(LuaBlock(listOf(loop))))
        }
    }

    private val a = LuaIntegerLiteral(12)
    private val b = LuaIntegerLiteral(7)
    private val c = LuaIntegerLiteral(2)

    @Test
    fun printsConditionalAssignment() {
        val name = LuaName("result")
        val statement = LuaIf(
            LuaBinaryOperation(GT, a, b),
            LuaBlock(listOf(LuaAssignment(name, LuaBooleanLiteral(false)))),
            LuaBlock(listOf(LuaAssignment(name, LuaBooleanLiteral(true)))),
        )
        val expected = """
            if 12 > 7 then
                result = false
            else
                result = true
            end
        """.trimIndent() + "\n"
        for (target in LuaTarget.entries) {
            assertEquals(expected, LuaPrinter(target).print(LuaBlock(listOf(statement))))
        }
    }

    @Test
    fun preservesGrouping() {
        for (target in LuaTarget.entries) {
            val printer = LuaPrinter(target)
            assertEquals("12 - (7 - 2)", printer.print(LuaBinaryOperation(SUB, a, LuaBinaryOperation(SUB, b, c))))
            assertEquals("(12 ^ 7) ^ 2", printer.print(LuaBinaryOperation(POW, LuaBinaryOperation(POW, a, b), c)))
            assertEquals("12 .. 7 .. 2", printer.print(LuaBinaryOperation(CONCAT, a, LuaBinaryOperation(CONCAT, b, c))))
        }
    }

    @Test
    fun floorDivisionRequiresLuauOrLua53() {
        val division = LuaBinaryOperation(FLOOR_DIV, b, c)
        assertEquals("7 // 2", LuaPrinter(LuaTarget.LUAU).print(division))
        assertEquals("7 // 2", LuaPrinter(LuaTarget.LUA_5_3).print(division))
        assertFailsWith<IllegalArgumentException> { LuaPrinter(LuaTarget.LUA_5_1).print(division) }
    }

    @Test
    fun unaryMinusAndExponentiation() {
        val negative = LuaUnaryOperation(LuaUnaryOperator.NEGATE, a)
        for (target in LuaTarget.entries) {
            val printer = LuaPrinter(target)
            assertEquals("(- 12) ^ 2", printer.print(LuaBinaryOperation(POW, negative, c)))
            assertEquals("- 12 ^ 2", printer.print(LuaUnaryOperation(LuaUnaryOperator.NEGATE, LuaBinaryOperation(POW, a, c))))
            assertEquals("- - 12", printer.print(LuaUnaryOperation(LuaUnaryOperator.NEGATE, negative)))
        }
    }

    @Test
    fun rejectsInvalidNames() {
        for (name in listOf("", "end", "1a", "a.b", "x\nprint()", "a-b", "nil")) {
            assertFailsWith<IllegalArgumentException> { LuaName(name) }
        }
    }

    @Test
    fun escapesBytesBeforeDigits() {
        val bytes = byteArrayOf(0, 49, 10, 34, 92, -1)
        val literal = LuaStringLiteral(bytes)
        bytes.fill(0)
        for (target in LuaTarget.entries) {
            assertEquals("\"\\0001\\010\\\"\\\\\\255\"", LuaPrinter(target).print(literal))
        }
    }

    @Test
    fun printsSeatingFunction() {
        val expected = """
            local function seatsLeft(capacity, reserved)
                local remaining = capacity - reserved
                return remaining
            end
            print(seatsLeft(12, 5))
        """.trimIndent() + "\n"
        for (target in LuaTarget.entries) {
            assertEquals(expected, LuaPrinter(target).print(seatingProgram()))
        }
    }
}

internal fun seatingProgram(): LuaBlock {
    val name = LuaName("seatsLeft")
    val capacity = LuaName("capacity")
    val reserved = LuaName("reserved")
    val remaining = LuaName("remaining")
    val variable = LuaLocalVariable(remaining, LuaBinaryOperation(SUB, capacity, reserved))
    val function = LuaLocalFunction(name, listOf(capacity, reserved), LuaBlock(listOf(variable), LuaReturn(remaining)))
    val call = LuaCall(name, listOf(LuaIntegerLiteral(12), LuaIntegerLiteral(5)))
    return LuaBlock(listOf(function, LuaCallStatement(LuaCall(LuaName("print"), listOf(call)))))
}
