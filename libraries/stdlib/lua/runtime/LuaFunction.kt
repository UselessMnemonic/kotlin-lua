/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.lua

/**
 * A native Lua function. A cast preserves the original value and rejects callable tables.
 * Use a forwarding lambda when a native API requires a function instead of a callable object.
 */
public interface LuaFunction : Function<dynamic> {
    public operator fun invoke(vararg args: dynamic): dynamic
}
