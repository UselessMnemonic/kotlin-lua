/*
 * Copyright 2010-2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.time

import kotlin.lua.LuaQualifier
import kotlin.lua.LuaString
import kotlin.lua.decodeUtf8
import kotlin.lua.toUtf8

@LuaQualifier("os")
private external fun date(format: LuaString): LuaString

// The epoch and units of os.time are implementation-dependent. Request UTC
// explicitly and use the common ISO parser at the resolution provided by Lua.
internal actual fun systemClockNow(): Instant =
    Instant.parse(date("!%Y-%m-%dT%H:%M:%SZ".toUtf8()).decodeUtf8())

internal actual fun serializedInstant(instant: Instant): Any =
    throw UnsupportedOperationException("Serialization is supported only in Kotlin/JVM")
