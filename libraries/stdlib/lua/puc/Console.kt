/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.io

import kotlin.lua.LuaQualifier
import kotlin.lua.LuaString
import kotlin.lua.decodeUtf8
import kotlin.lua.toUtf8

@LuaQualifier("io")
private external fun write(message: LuaString)

@LuaQualifier("io")
private external fun read(): LuaString?

public actual fun print(message: Any?) {
    write(message.toString().toUtf8())
}

public actual fun println() {
    write("\n".toUtf8())
}

public actual fun println(message: Any?) {
    print(message)
    println()
}

@SinceKotlin("1.6")
public actual fun readln(): String =
    readlnOrNull() ?: throw ReadAfterEOFException("EOF has already been reached")

@SinceKotlin("1.6")
public actual fun readlnOrNull(): String? = read()?.decodeUtf8()?.removeSuffix("\r")
