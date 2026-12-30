/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.transformers.irToLua

import org.jetbrains.kotlin.ir.backend.lua.runtime.LuaBuiltIns
import org.jetbrains.kotlin.ir.expressions.IrCatch
import org.jetbrains.kotlin.ir.expressions.IrExpression
import org.jetbrains.kotlin.ir.expressions.IrTry
import org.jetbrains.kotlin.lua.ast.*
import org.jetbrains.kotlin.lua.ast.LuaBinaryOperator.*
import java.util.IdentityHashMap

/**
 * Like [LuaExceptionTranslator], separate the protected operation from the status dispatch.
 * Keep both as blocks so their internal suspension points remain visible to the state machine.
 * Each block has a local return target, including exits encoded by the ordinary try translator.
 */
internal class LuaCoroutineRegions(private val freshName: () -> LuaName) {
    class Region(val result: LuaName, val status: LuaName?)

    private val regions = IdentityHashMap<LuaDo, Region>()
    fun isEmpty(): Boolean = regions.isEmpty()
    operator fun get(statement: LuaDo): Region? = regions[statement]

    fun translate(
        expression: IrTry,
        output: MutableList<LuaStatement>,
        bindCatch: (IrCatch, LuaName) -> LuaExpression?,
        body: (IrExpression) -> LuaBlock,
        cleanup: (IrExpression) -> LuaBlock,
    ): LuaName {
        fun region(operation: LuaBlock, status: LuaName? = null): LuaName {
            val value = freshName()
            output += LuaLocalVariable(value, LuaNilLiteral)
            val block = LuaDo(operation)
            regions[block] = Region(value, status)
            output += block
            return value
        }

        fun protect(operation: LuaBlock, finish: (LuaName, LuaName) -> LuaBlock): LuaName {
            val ok = freshName()
            output += LuaLocalVariable(ok, LuaBooleanLiteral(true))
            val value = region(operation, ok)
            return region(finish(ok, value))
        }

        val operation = body(expression.tryResult)
        val start = output.size
        val handled = if (expression.catches.isEmpty()) null else protect(operation) { ok, value ->
            val success = LuaIf(ok, LuaBlock(emptyList(), LuaReturn(value)))
            val rethrow = LuaBlock(listOf(raise(value)))
            val dispatch = expression.catches.foldRight(rethrow) { handler, otherwise ->
                val matches = bindCatch(handler, value)
                val branch = body(handler.result)
                if (matches == null) branch else LuaBlock(listOf(LuaIf(matches, branch, otherwise)))
            }
            dispatch.copy(statements = listOf(success) + dispatch.statements)
        }

        val finalizer = expression.finallyExpression ?: return requireNotNull(handled)
        // A throw in a catch must run cleanup without re-entering the same catch group.
        val pending = if (handled == null) operation else {
            val inner = output.subList(start, output.size)
            LuaBlock(inner.toList(), LuaReturn(handled)).also { inner.clear() }
        }
        return protect(pending) { ok, value ->
            val rethrow = LuaIf(LuaUnaryOperation(LuaUnaryOperator.NOT, ok), LuaBlock(listOf(raise(value))))
            val block = cleanup(finalizer)
            if (block.returnStatement != null) block else LuaBlock(block.statements + rethrow, LuaReturn(value))
        }
    }
}

private fun raise(value: LuaName): LuaCallStatement = LuaCallStatement(LuaCall(LuaBuiltIns.error, listOf(value, LuaIntegerLiteral(0))))

/**
 * Split at the single-result temporaries emitted for suspend calls. Each invocation owns a
 * resume closure. Its upvalues survive a return to the caller, including a suspension in a loop.
 */
internal class LuaCoroutineStateMachine(
    private val frame: LuaName,
    private val points: Set<LuaLocalVariable>,
    private val helpers: LuaCoroutineHelpers,
    private val regions: LuaCoroutineRegions,
) {
    private val handler = name("Handler")
    private val failure = name("Failure")
    private var scope: Scope? = null
    private val state = name("State")
    private val resume = name("Resume")
    private val result = name("Result")
    private val spills = linkedSetOf<LuaName>()
    private val states = mutableListOf<State>()
    private val pointsByName = points.associateBy { it.name }
    private var loweredPoints = 0

    private fun name(suffix: String): LuaName = LuaName(frame.identifier + suffix)

    private inner class State {
        val id = LuaIntegerLiteral(states.size.toLong())
        val statements = mutableListOf<LuaStatement>()
        var exit: LuaReturn? = null

        init {
            states += this
        }

        fun jump(target: State) {
            statements += LuaAssignment(state, target.id)
        }

        fun branch(condition: LuaExpression, yes: State, no: State) {
            fun go(target: State) = LuaBlock(listOf(LuaAssignment(state, target.id)))
            statements += LuaIf(condition, go(yes), go(no))
        }
    }

    fun lower(body: LuaBlock): LuaBlock {
        val entry = State()
        emit(body, entry, null, null)
        if (loweredPoints != points.size) {
            throw LuaCodegenException("Unsupported suspension in a protected or nested function")
        }
        // Leave single-state temporaries in their lexical block. Lua 5.1 has a particularly
        // small upvalue limit, and code after inlining can easily contain many temporaries.
        val locals = states.flatMapTo(mutableSetOf()) { segment ->
            segment.statements.mapNotNull {
                when (it) {
                    is LuaLocalVariable -> it.name
                    is LuaLocalFunction -> it.name
                    else -> null
                }
            }
        }
        val owners = mutableMapOf<LuaName, State>()
        for (segment in states) {
            LuaBlock(segment.statements, segment.exit).visitNames { name ->
                if (name !in locals) return@visitNames
                val previous = owners.put(name, segment)
                if (previous != null && previous !== segment) spills += name
            }
        }
        val dispatch = states.map {
            val block = LuaBlock(it.statements.map(::spill), it.exit)
            LuaIf(LuaBinaryOperation(EQ, state, it.id), block)
        }
        val loop = LuaWhile(LuaBooleanLiteral(true), LuaBlock(dispatch))
        val declarations = buildList {
            add(LuaLocalVariable(state, entry.id))
            add(LuaLocalVariable(frame, LuaNilLiteral))
            for (slot in spills) add(LuaLocalVariable(slot, LuaNilLiteral))
            if (handler in spills) {
                val run = name("Run")
                add(LuaLocalFunction(run, listOf(result), LuaBlock(listOf(loop))))
                add(LuaLocalFunction(resume, listOf(result), protectedResume(run)))
            } else {
                add(LuaLocalFunction(resume, listOf(result), LuaBlock(listOf(loop))))
            }
            add(LuaAssignment(frame, helpers.frame(resume)))
        }
        return LuaBlock(declarations, LuaReturn(helpers.start(frame, resume)))
    }

    // Only the current execution segment is protected. Returning the suspension marker
    // leaves the handler installed. A failed getOrThrow on re-entry follows the same edge
    // as an immediate throw, including when the native error payload itself is nil.
    private fun protectedResume(run: LuaName): LuaBlock {
        val ok = name("Ok")
        val value = name("Value")
        val attempt = listOf(
            LuaMultipleAssignment(listOf(ok, value), LuaCall(LuaBuiltIns.pcall, listOf(run, result))),
            LuaIf(ok, LuaBlock(emptyList(), LuaReturn(value))),
            LuaIf(LuaBinaryOperation(EQ, handler, LuaNilLiteral), LuaBlock(listOf(raise(value)))),
            LuaAssignment(failure, value),
            LuaAssignment(state, handler),
        )
        return LuaBlock(
            listOf(
                LuaLocalVariable(ok, LuaNilLiteral),
                LuaLocalVariable(value, LuaNilLiteral),
                LuaWhile(LuaBooleanLiteral(true), LuaBlock(attempt)),
            )
        )
    }

    private inner class Scope(val value: LuaName, val done: State, val handler: State?)

    private fun emitRegion(block: LuaBlock, entry: State, region: LuaCoroutineRegions.Region): State {
        val outer = scope
        val caught = region.status?.let { State() }
        val done = State()
        if (caught != null) {
            spills += handler
            spills += failure
            entry.statements += LuaAssignment(handler, caught.id)
            caught.statements += LuaAssignment(requireNotNull(region.status), LuaBooleanLiteral(false))
            caught.statements += LuaAssignment(region.result, failure)
            caught.jump(done)
            done.statements += LuaAssignment(handler, outer?.handler?.id ?: LuaNilLiteral)
        }
        scope = Scope(region.result, done, caught ?: outer?.handler)
        emit(block, entry, done, null)
        scope = outer
        return done
    }

    private fun suspendCall(call: LuaLocalVariable, before: State): State {
        loweredPoints++
        spills += call.name
        val resumed = State()
        val after = State()
        // Save the label before invoking user code: it may resume us before returning the marker.
        // Keep its immediate result off the frame until we know which path owns completion.
        before.jump(resumed)
        val value = name("Immediate" + before.id.value)
        before.statements += LuaLocalVariable(value, call.initializer)
        before.statements += LuaIf(LuaCall(LuaBuiltIns.rawequal, listOf(value, helpers.suspended())), LuaBlock(emptyList(), LuaReturn(value)))
        before.statements += LuaAssignment(call.name, value)
        before.jump(after)
        resumed.statements += LuaAssignment(call.name, helpers.result(result))
        resumed.jump(after)
        return after
    }

    private fun spill(statement: LuaStatement): LuaStatement = when {
        statement is LuaLocalVariable && statement.name in spills -> LuaAssignment(statement.name, statement.initializer)
        statement is LuaLocalFunction && statement.name in spills -> statement.copy(forwardDeclared = true)
        else -> statement
    }

    // Preserve nested lexical scopes and native loop captures whenever their control flow
    // stays inside one state. A break targeting a split loop must instead become a jump.
    private fun LuaBlock.needsSplit(splitBreak: Boolean): Boolean =
        returnStatement != null && scope != null || statements.any { it.needsSplit(splitBreak) }

    // A do-while with continue hoists its declarations outside the one-shot repeat.
    // The original initializer and its unique temporary then appear in an assignment.
    private fun LuaAssignment.point(): LuaLocalVariable? =
        pointsByName[name]?.takeIf { it.initializer === value }

    private fun LuaStatement.needsSplit(splitBreak: Boolean): Boolean = when (this) {
        is LuaLocalVariable -> this in points
        is LuaAssignment -> point() != null
        is LuaIf -> thenBlock.needsSplit(splitBreak) || elseBlock?.needsSplit(splitBreak) == true
        is LuaDo -> regions[this] != null || body.needsSplit(splitBreak)
        is LuaNumericFor -> body.needsSplit(false)
        is LuaGenericFor -> body.needsSplit(false)
        is LuaWhile -> body.needsSplit(false)
        is LuaRepeat -> body.needsSplit(false)
        LuaBreak -> splitBreak
        else -> false
    }

    private fun emit(block: LuaBlock, entry: State, next: State?, breakTarget: State?) {
        var current = entry
        for (statement in block.statements) {
            if (!statement.needsSplit(breakTarget != null)) {
                current.statements += statement
                continue
            }
            when (statement) {
                is LuaLocalVariable -> current = suspendCall(statement, current)
                is LuaAssignment -> current = suspendCall(requireNotNull(statement.point()), current)
                is LuaIf -> {
                    val yes = State()
                    val no = statement.elseBlock?.let { State() }
                    val join = State()
                    current.branch(statement.condition, yes, no ?: join)
                    emit(statement.thenBlock, yes, join, breakTarget)
                    if (no != null) emit(requireNotNull(statement.elseBlock), no, join, breakTarget)
                    current = join
                }
                is LuaDo -> {
                    val region = regions[statement]
                    if (region != null) current = emitRegion(statement.body, current, region)
                    else {
                        val join = State()
                        emit(statement.body, current, join, breakTarget)
                        current = join
                    }
                }
                is LuaWhile -> {
                    val test = State()
                    val body = State()
                    val done = State()
                    current.jump(test)
                    test.branch(statement.condition, body, done)
                    emit(statement.body, body, test, done)
                    current = done
                }
                is LuaRepeat -> {
                    val body = State()
                    val test = State()
                    val done = State()
                    current.jump(body)
                    emit(statement.body, body, test, done)
                    test.branch(statement.until, done, body)
                    current = done
                }
                is LuaNumericFor -> current = numericFor(statement, current)
                is LuaGenericFor -> current = genericFor(statement, current)
                LuaBreak -> {
                    current.jump(requireNotNull(breakTarget))
                    return
                }
                else -> current.statements += statement
            }
        }
        val target = scope
        if (block.returnStatement != null && target != null) {
            block.returnStatement?.value?.let { current.statements += LuaAssignment(target.value, it) }
            current.jump(target.done)
        } else if (block.returnStatement != null || next == null) {
            current.exit = LuaReturn(block.returnStatement?.value ?: helpers.unit())
        } else current.jump(next)
    }

    private fun State.save(suffix: String, value: LuaExpression): LuaName {
        val slot = name(suffix + id.value)
        spills += slot
        statements += LuaAssignment(slot, value)
        return slot
    }

    private fun numericFor(loop: LuaNumericFor, entry: State): State {
        val index = loop.name
        spills += index
        entry.statements += LuaAssignment(index, loop.first)
        val limit = entry.save("Limit", loop.last)
        val step = entry.save("Step", loop.step ?: LuaIntegerLiteral(1))
        val test = State()
        val body = State()
        val advance = State()
        val done = State()
        entry.jump(test)
        val ascending = LuaBinaryOperation(GT, step, LuaIntegerLiteral(0))
        val descending = LuaBinaryOperation(LE, step, LuaIntegerLiteral(0))
        test.branch(
            LuaBinaryOperation(
                OR,
                LuaBinaryOperation(AND, ascending, LuaBinaryOperation(LE, index, limit)),
                LuaBinaryOperation(AND, descending, LuaBinaryOperation(GE, index, limit)),
            ), body, done,
        )
        emit(loop.body, body, advance, done)
        advance.statements += LuaAssignment(index, LuaBinaryOperation(ADD, index, step))
        advance.jump(test)
        return done
    }

    private fun genericFor(loop: LuaGenericFor, entry: State): State {
        val iterator = name("Iterator" + entry.id.value)
        val source = name("Source" + entry.id.value)
        val control = name("Control" + entry.id.value)
        val inputs = listOf(iterator, source, control)
        spills += inputs
        spills += loop.names
        entry.statements += LuaMultipleAssignment(inputs, loop.source)
        val test = State()
        val body = State()
        val done = State()
        entry.jump(test)
        test.statements += LuaMultipleAssignment(loop.names, LuaCall(iterator, listOf(source, control)))
        test.statements += LuaAssignment(control, loop.names.first())
        test.branch(LuaBinaryOperation(NEQ, control, LuaNilLiteral), body, done)
        emit(loop.body, body, test, done)
        return done
    }
}

private fun LuaBlock.visitNames(visit: (LuaName) -> Unit) {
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
