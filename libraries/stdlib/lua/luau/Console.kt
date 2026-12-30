/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.io

import kotlin.lua.LuaName
import kotlin.lua.LuaString
import kotlin.lua.toUtf8

@LuaName("print")
private external fun printLine(message: LuaString)

// Luau only provides line-oriented output. Like Kotlin/JS, buffer partial lines.
private var pending = ""

public actual fun print(message: Any?) {
    val text = pending + message.toString()
    val end = text.lastIndexOf('\n')
    pending = text.substring(end + 1)
    if (end >= 0) printLine(text.substring(0, end).toUtf8())
}

public actual fun println() {
    val line = pending
    pending = ""
    printLine(line.toUtf8())
}

public actual fun println(message: Any?) {
    val line = pending + message.toString()
    pending = ""
    printLine(line.toUtf8())
}

@SinceKotlin("1.6")
public actual fun readln(): String = throw UnsupportedOperationException("readln is not supported in Luau")

@SinceKotlin("1.6")
public actual fun readlnOrNull(): String? = throw UnsupportedOperationException("readlnOrNull is not supported in Luau")
