/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.transformers.irToLua

import org.jetbrains.kotlin.lua.ast.*
import org.jetbrains.kotlin.lua.config.LuaTarget

private const val MAX_LOCALS = 200

internal val LuaStatement.localName: LuaName?
    get() = when (this) {
        is LuaLocalVariable -> name
        // The declaration already reserved a local for forward definitions.
        is LuaLocalFunction -> if (forwardDeclared) null else name
        else -> null
    }

/** Allocate after emission so lazy runtime helpers and linked declarations count only when present. */
internal fun printLuaChunk(target: LuaTarget, chunk: LuaBlock): String {
    val locals = chunk.statements.mapNotNull { it.localName }

    // One slot holds the table itself. Keep the earliest declarations local,
    // including frequently referenced runtime helpers.
    val spilled = linkedSetOf<LuaName>()
    if (locals.size > MAX_LOCALS) spilled.addAll(locals.drop(MAX_LOCALS - 1))
    LuaUpvalues(target, spilled).visit(chunk)
    if (spilled.isEmpty()) return LuaPrinter(target).print(chunk)

    val table = LuaName("chunk")
    val bindings = LuaBindings(table, spilled)
    val declaration = LuaLocalVariable(table, LuaEmptyTable)
    return LuaPrinter(target, bindings).print(chunk.copy(statements = listOf(declaration) + chunk.statements))
}
