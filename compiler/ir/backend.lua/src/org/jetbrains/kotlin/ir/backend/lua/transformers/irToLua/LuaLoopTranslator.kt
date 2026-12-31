/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.transformers.irToLua

import org.jetbrains.kotlin.ir.IrElement
import org.jetbrains.kotlin.ir.IrStatement
import org.jetbrains.kotlin.ir.backend.lua.LuaStatementOrigin
import org.jetbrains.kotlin.ir.declarations.IrDeclarationOrigin
import org.jetbrains.kotlin.ir.declarations.IrFunction
import org.jetbrains.kotlin.ir.declarations.IrVariable
import org.jetbrains.kotlin.ir.expressions.*
import org.jetbrains.kotlin.ir.symbols.IrSimpleFunctionSymbol
import org.jetbrains.kotlin.ir.symbols.IrValueSymbol
import org.jetbrains.kotlin.ir.symbols.UnsafeDuringIrConstructionAPI
import org.jetbrains.kotlin.ir.types.IrDynamicType
import org.jetbrains.kotlin.ir.types.isByte
import org.jetbrains.kotlin.ir.types.isInt
import org.jetbrains.kotlin.ir.types.isLong
import org.jetbrains.kotlin.ir.types.isShort
import org.jetbrains.kotlin.ir.types.isString
import org.jetbrains.kotlin.ir.util.kotlinFqName
import org.jetbrains.kotlin.ir.visitors.IrVisitorVoid
import org.jetbrains.kotlin.ir.visitors.acceptChildrenVoid
import org.jetbrains.kotlin.lua.ast.*

/** Shared structured loop translation for Lua 5.1 and Luau. */
internal class LuaLoopTranslator(
    function: IrFunction,
    private val freshName: () -> LuaName,
    private val ipairsArrayOf: IrSimpleFunctionSymbol?,
) {
    private val denseArrayReads = mutableMapOf<IrValueSymbol, Int>()
    private val continued = mutableSetOf<IrLoop>()
    private val active = mutableListOf<Frame>()
    fun activeLoops(): Set<IrLoop> = active.mapTo(mutableSetOf()) { it.loop }

    init {
        analyze(function)
    }

    fun analyze(container: IrElement) {
        container.acceptChildrenVoid(object : IrVisitorVoid() {
            override fun visitElement(element: IrElement) = element.acceptChildrenVoid(this)

            override fun visitVariable(declaration: IrVariable) {
                if (ipairsArrayOf != null && !declaration.isVar && declaration.initializer.isDenseArrayLiteral()) {
                    denseArrayReads[declaration.symbol] = 0
                }
                visitElement(declaration)
            }

            override fun visitGetValue(expression: IrGetValue) {
                val count = denseArrayReads[expression.symbol] ?: return
                denseArrayReads[expression.symbol] = count + 1
            }

            override fun visitContinue(jump: IrContinue) {
                continued += jump.loop
            }
        })
    }

    // A fresh literal has no keys past n. A single read by this loop rules out
    // aliases, including captures and unchecked writes that could change its shape.
    fun canUseIpairs(source: IrExpression): Boolean =
        source.isDenseArrayLiteral() || source is IrGetValue && denseArrayReads[source.symbol] == 1

    private fun IrExpression?.isDenseArrayLiteral(): Boolean {
        if (this !is IrCall || symbol != ipairsArrayOf) return false
        val elements = (arguments.single() as? IrVararg)?.elements ?: return false
        // Prove the stored values, not just their declared types. In particular,
        // a non-null value class can have a nullable underlying representation.
        return elements.isNotEmpty() && elements.all { element ->
            val value = if (element is IrComposite && element.origin == LuaStatementOrigin.BOX_SCALAR) {
                element.statements.singleOrNull()
            } else element
            value is IrConst && value.value != null
        }
    }

    private inner class Frame(val loop: IrLoop) {
        val wrapped = loop in continued
        val exit = lazy(freshName)
        val propagate = lazy(freshName)
    }

    fun jump(jump: IrBreakContinue, output: MutableList<LuaStatement>) {
        // A labeled jump must leave each intervening loop before reaching its target.
        for (frame in active.asReversed()) {
            if (frame.loop === jump.loop) {
                if (frame.wrapped && jump is IrBreak) {
                    output += LuaAssignment(frame.exit.value, LuaBooleanLiteral(true))
                }
                output += LuaBreak
                return
            }
            output += LuaAssignment(frame.propagate.value, LuaBooleanLiteral(true))
        }
        error("Jump outside its enclosing loop")
    }

    fun translateFor(
        loop: IrWhileLoop,
        output: MutableList<LuaStatement>,
        body: () -> LuaBlock,
        statement: (LuaBlock) -> LuaStatement,
    ) {
        val frame = Frame(loop)
        active += frame
        frame.emit(output, body(), statement)
    }

    private fun Frame.emit(output: MutableList<LuaStatement>, body: LuaBlock, statement: (LuaBlock) -> LuaStatement) {
        active.removeAt(active.lastIndex)
        if (propagate.isInitialized()) output += LuaLocalVariable(propagate.value, LuaBooleanLiteral(false))
        output += statement(if (wrapped) wrap(body) else body)
        if (propagate.isInitialized()) output += breakIf(propagate.value)
    }

    fun translate(
        loop: IrLoop,
        output: MutableList<LuaStatement>,
        block: (List<IrStatement>) -> LuaBlock,
        expression: MutableList<LuaStatement>.(IrExpression) -> LuaExpression,
    ) {
        val frame = Frame(loop)
        active += frame
        val translated = block(loop.body.asBodyStatements())
        // A direct exit skips the do-while condition. Lua 5.1 also requires break/return
        // to be the last statement in its block. A continue still needs the condition.
        val exitsBody = translated.returnStatement != null || translated.statements.lastOrNull() == LuaBreak
        val conditionStatements = mutableListOf<LuaStatement>()
        val condition = if (loop is IrDoWhileLoop && exitsBody && !frame.wrapped) {
            LuaBooleanLiteral(false)
        } else {
            conditionStatements.expression(loop.condition)
        }
        val stop = if (condition is LuaBooleanLiteral) LuaBooleanLiteral(!condition.value)
        else LuaUnaryOperation(LuaUnaryOperator.NOT, condition)
        frame.emit(output, translated) { iteration ->
            when (loop) {
                is IrWhileLoop -> {
                    if (conditionStatements.isEmpty()) {
                        LuaWhile(condition, iteration)
                    } else {
                        // As in K/JS block decomposition, evaluate condition statements on every test.
                        conditionStatements += breakIf(stop)
                        LuaWhile(LuaBooleanLiteral(true), iteration.copy(statements = conditionStatements + iteration.statements))
                    }
                }
                is IrDoWhileLoop -> {
                    val statements = iteration.statements + conditionStatements
                    LuaRepeat(iteration.copy(statements = statements), stop)
                }
                else -> error("Unexpected IR loop: $loop")
            }
        }
    }

    // Breaking a one-shot repeat skips the rest of the body but still tests the loop condition.
    private fun Frame.wrap(body: LuaBlock): LuaBlock {
        val statements = mutableListOf<LuaStatement>()
        if (exit.isInitialized()) statements += LuaLocalVariable(exit.value, LuaBooleanLiteral(false))
        val inner = if (loop is IrDoWhileLoop) {
            // Locals declared in a do body remain visible in its condition.
            body.copy(statements = body.statements.map {
                if (it is LuaLocalVariable) {
                    statements += LuaLocalVariable(it.name, LuaNilLiteral)
                    LuaAssignment(it.name, it.initializer)
                } else it
            })
        } else body
        statements += LuaRepeat(inner, LuaBooleanLiteral(true))
        if (exit.isInitialized()) statements += breakIf(exit.value)
        if (propagate.isInitialized()) statements += breakIf(propagate.value)
        return LuaBlock(statements)
    }

    private fun breakIf(condition: LuaExpression): LuaIf = LuaIf(condition, LuaBlock(listOf(LuaBreak)))
}

// A for-loop block carries its iterator and inner while as a single unit.
internal fun IrStatement?.asBodyStatements(): List<IrStatement> =
    if (this is IrContainerExpression && origin != IrStatementOrigin.FOR_LOOP) statements else listOfNotNull(this)

// Match the synthetic header used by ForLoopsLowering. HeaderProcessor expects
// an Iterator and an IrCall, but dynamic invocation has neither.
@OptIn(UnsafeDuringIrConstructionAPI::class)
internal fun IrContainerExpression.forLoopSource(): IrExpression? {
    if (origin != IrStatementOrigin.FOR_LOOP) return null
    val iterator = statements.firstOrNull() as? IrVariable ?: return null
    if (iterator.origin != IrDeclarationOrigin.FOR_LOOP_ITERATOR) return null
    val initializer = iterator.initializer
    if (initializer is IrCall) {
        val source = initializer.arguments.singleOrNull() ?: return null
        // The deserialized CharSequence extension call can have no origin.
        if (source.type.isString()) return source.takeIf { initializer.symbol.owner.kotlinFqName.asString() == "kotlin.text.iterator" }
        if (initializer.origin != IrStatementOrigin.FOR_LOOP_ITERATOR) return null
        return source
    }
    val call = initializer as? IrDynamicOperatorExpression ?: return null
    if (call.operator != IrDynamicOperator.INVOKE) return null
    val member = call.receiver as? IrDynamicMemberExpression ?: return null
    return member.receiver.takeIf { member.memberName == "iterator" && it.type is IrDynamicType }
}

// Follow the common range handlers, retaining the original bounds for Lua's numeric for.
internal enum class ProgressionOperation { CLOSED, OPEN_END, DESCENDING, STEP, REVERSED }

@OptIn(UnsafeDuringIrConstructionAPI::class)
internal fun IrCall.progressionOperation(long: Boolean): ProgressionOperation? {
    val callee = symbol.owner
    val name = callee.kotlinFqName.asString()
    // Verify the receiver recursively down to the two operands of the base range.
    fun matches(index: Int) = callee.parameters[index].type.let { if (long) it.isLong() else it.isInt() }
    if (name == "kotlin.ranges.reversed" && callee.parameters.size == 1) return ProgressionOperation.REVERSED
    if (callee.parameters.size != 2) return null
    if (name == "kotlin.ranges.step") {
        return ProgressionOperation.STEP.takeIf { matches(1) || long && callee.parameters[1].type.isInt() }
    }
    // Mixed signed bounds form a Long progression when either operand is Long.
    if (long && !matches(0) && !matches(1)) return null
    fun boundType(index: Int): String? = with(callee.parameters[index].type) {
        when {
            isInt() -> "Int"
            long && isLong() -> "Long"
            long && isByte() -> "Byte"
            long && isShort() -> "Short"
            else -> null
        }
    }
    val type = boundType(0) ?: return null
    if (boundType(1) == null) return null
    return when (name) {
        "kotlin.$type.rangeTo" -> ProgressionOperation.CLOSED
        "kotlin.$type.rangeUntil", "kotlin.ranges.until" -> ProgressionOperation.OPEN_END
        "kotlin.ranges.downTo" -> ProgressionOperation.DESCENDING
        else -> null
    }
}

internal data class LuaIntProgression(
    val first: LuaExpression,
    val last: LuaExpression,
    val descending: Boolean,
    val magnitude: LuaExpression = LuaIntegerLiteral(1),
    val indexedArray: LuaName? = null,
) {
    fun loop(name: LuaName, body: LuaBlock): LuaNumericFor {
        val stride = when {
            descending -> LuaUnaryOperation(LuaUnaryOperator.NEGATE, magnitude)
            magnitude == LuaIntegerLiteral(1) -> null
            else -> magnitude
        }
        return LuaNumericFor(name, first, last, stride, body)
    }

    // Lua can stop at an unaligned limit. A following step or reversed needs the
    // actual last element. The distance between any two Int bounds is exact here.
    fun alignedLast(): LuaExpression {
        val distance = if (descending) LuaBinaryOperation(LuaBinaryOperator.SUB, first, last)
        else LuaBinaryOperation(LuaBinaryOperator.SUB, last, first)
        val remainder = LuaBinaryOperation(LuaBinaryOperator.MOD, distance, magnitude)
        return LuaBinaryOperation(if (descending) LuaBinaryOperator.ADD else LuaBinaryOperator.SUB, last, remainder)
    }
}
