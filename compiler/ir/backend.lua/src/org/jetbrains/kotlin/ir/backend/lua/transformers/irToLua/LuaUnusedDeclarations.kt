/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.transformers.irToLua

import org.jetbrains.kotlin.ir.backend.lua.runtime.LuaBuiltIns
import org.jetbrains.kotlin.lua.ast.*
import java.util.Collections
import java.util.IdentityHashMap

/**
 * Generated helpers and metatables have no edges in Kotlin IR. Trace their actual
 * uses before partitioning the program, using the same binding identity as LuaBindings.
 * Keep the entire setup of a live table, including aliases and metamethods.
 */
internal fun reachableStatements(statements: List<LuaStatement>, entry: LuaBlock, stringConstants: Set<LuaName>): Set<LuaStatement> {
    val definitions = IdentityHashMap<LuaName, MutableList<LuaStatement>>()
    val live = Collections.newSetFromMap(IdentityHashMap<LuaStatement, Boolean>())
    val worklist = ArrayDeque<LuaStatement>()

    fun enqueue(statement: LuaStatement) {
        if (live.add(statement)) worklist.addLast(statement)
    }

    for (statement in statements) {
        val owner = when (statement) {
            is LuaLocalFunction -> statement.name
            is LuaLocalVariable -> statement.name.takeIf { statement.initializer.isGeneratedAllocation() }
            is LuaAssignment -> statement.name.takeIf { it in stringConstants }
            is LuaFunctionAssignment -> statement.target.receiver
            is LuaIndexAssignment -> statement.target.receiver
            else -> null
        }
        if (owner == null) enqueue(statement) else definitions.getOrPut(owner) { mutableListOf() }.add(statement)
    }

    fun use(name: LuaName) {
        definitions.remove(name)?.forEach(::enqueue)
    }

    entry.visitNames(::use)
    while (worklist.isNotEmpty()) LuaBlock(listOf(worklist.removeFirst())).visitNames(::use)
    return live
}

// Only elide known compiler allocations. Keep arbitrary calls (in particular
// module loading), numeric model checks and other executable setup in order.
private fun LuaExpression.isGeneratedAllocation(): Boolean = when (this) {
    LuaEmptyTable, LuaNilLiteral, is LuaIntegerLiteral, is LuaBooleanLiteral -> true
    is LuaCall -> callee === LuaBuiltIns.setmetatable && arguments.firstOrNull() === LuaEmptyTable && arguments.lastOrNull() is LuaName
    else -> false
}
