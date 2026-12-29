/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.lua

private external fun getmetatable(value: Any): Any?
private external fun setmetatable(table: LuaTable, metatable: Any?): LuaTable

// Obtain the compiler's KArray identity once without duplicating its layout.
private val arrayMetatable = getmetatable(emptyArray<Any?>())

/** Exposes the same one-based storage. Preserve its length, metatable and element types. */
public fun Array<*>.asLuaTable(): LuaTable = this as Any as LuaTable

/**
 * Shares this table with a Kotlin array. The length is [size], the packed field `n`,
 * or the contiguous prefix starting at key one, in that order. Holes read as null.
 * An existing array keeps its length. Plain tables must be mutable, have no metatable
 * and leave the `size` property available for the Kotlin array.
 */
public fun LuaTable.asArray(size: Int? = null): Array<dynamic> {
    val value: Any = this
    if (value is Array<*>) {
        if (size != null && size != value.size) throw IllegalArgumentException()
        return value
    }
    val table: dynamic = this
    if (getmetatable(this) != null || table.size != null) throw IllegalArgumentException()
    val count = size ?: packedLength(table)
    if (count < 0) throw IllegalArgumentException()
    table.n = count
    setmetatable(this, arrayMetatable)
    return table
}

private fun packedLength(table: dynamic): Int {
    val count: dynamic = table.n
    if (count != null) {
        if (count !is Double && count !is Int) throw IllegalArgumentException()
        val number: Double = count
        if (number < 0.0 || number > 2147483647.0 || number % 1.0 != 0.0) throw IllegalArgumentException()
        return number.toInt()
    }
    var length = 0
    while (length < Int.MAX_VALUE && table[length + 1] != null) length++
    return length
}
