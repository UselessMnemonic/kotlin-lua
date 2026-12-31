/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.lua.ast

/** Generated references share the declaration's LuaName. Unrelated scopes may reuse its spelling. */
class LuaBindings(private val parent: LuaBindings? = null) {
    internal val depth: Int = (parent?.depth ?: -1) + 1
    private val slots = java.util.IdentityHashMap<LuaName, String>()

    constructor(table: LuaName, names: Collection<LuaName>) : this() {
        bind(table, names)
    }

    fun bind(table: LuaName, names: Collection<LuaName>) {
        for (name in names) slots[name] = "${table.identifier}.${name.identifier}"
    }

    internal fun bindParameters(table: LuaName, parameters: List<LuaName>) {
        for ((index, parameter) in parameters.withIndex()) slots[parameter] = "${table.identifier}[${index + 1}]"
    }

    operator fun get(name: LuaName): String? = slots[name] ?: parent?.get(name)
}
