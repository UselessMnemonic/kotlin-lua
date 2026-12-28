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

/** Encodes this string as UTF-8, replacing each isolated surrogate with U+FFFD. */
public fun String.toUtf8(): LuaString = utf8()

/** Decodes UTF-8, throwing [IllegalArgumentException] for malformed input. */
public fun LuaString.decodeUtf8(): String = kotlin.lua.internal.stringFromUtf8(this)

/** A native Lua coroutine handle. */
public interface LuaThread

public typealias LuaNumber = Double
