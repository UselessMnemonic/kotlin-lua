/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.lua.ast

/** Generated references share the declaration's LuaName. Unrelated scopes may reuse its spelling. */
class LuaBindings(table: LuaName, names: Collection<LuaName>) {
    private val slots = java.util.IdentityHashMap<LuaName, String>(names.size)

    init {
        for (name in names) slots[name] = "${table.identifier}.${name.identifier}"
    }

    operator fun get(name: LuaName): String? = slots[name]
}
