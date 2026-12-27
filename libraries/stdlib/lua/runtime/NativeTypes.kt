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

/** A native Lua coroutine handle. */
public interface LuaThread

public typealias LuaNumber = Double
