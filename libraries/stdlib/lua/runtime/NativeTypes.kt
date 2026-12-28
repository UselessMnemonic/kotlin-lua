/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.lua

/** A native table, including Kotlin values stored as tables. A cast preserves the metatable. */
public interface LuaTable {
    public operator fun get(key: dynamic): dynamic
    public operator fun set(key: dynamic, value: dynamic)
}

/** An immutable native Lua byte string. Its bytes may contain zeros and need not be valid UTF-8. */
public interface LuaString

/**
 * Returns the canonical WTF-8 encoding of this string, including isolated surrogates.
 * For well-formed Unicode text this is also its UTF-8 encoding.
 */
public fun String.toWtf8(): LuaString = kotlin.lua.internal.stringBytes(this)

/**
 * Decodes canonical WTF-8 bytes, preserving isolated UTF-16 surrogates.
 *
 * @throws IllegalArgumentException if the bytes are malformed or encode a surrogate pair
 * as two separate three-byte sequences instead of a single four-byte sequence.
 */
public fun LuaString.decodeWtf8(): String =
    kotlin.lua.internal.stringFromWtf8(kotlin.lua.internal.checkedWtf8(this))

/** A native Lua coroutine handle. */
public interface LuaThread

public typealias LuaNumber = Double
