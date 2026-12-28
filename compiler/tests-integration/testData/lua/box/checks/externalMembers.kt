@file:Suppress("UNCHECKED_CAST_TO_EXTERNAL_INTERFACE", "UNCHECKED_CAST")

import kotlin.lua.*

external interface string {
    fun sub(first: Int, last: Int): LuaString
    companion object {
        val sub: LuaFunction
    }
}

external object coroutine {
    val create: LuaFunction
}

external interface Slots {
    var name: String
    operator fun get(key: Int): Int
    operator fun set(key: Int, value: Int)
}

private class Token
private var calls = 0
private fun source(): string {
    calls++
    val text: Any = "abcd".toWtf8()
    return text as string
}

fun box(): String {
    val bound = source()::sub
    if (bound(2, 3) != "bc".toWtf8() || calls != 1) return "bound"
    if (source().sub(1, 2) != "ab".toWtf8() || calls != 2) return "receiver"
    if (string.sub("abcd".toWtf8(), 3, 4) != "cd".toWtf8()) return "companion"
    val thread: Any = coroutine.create({ 1 })
    if (thread !is LuaThread) return "thread"
    val token: Any = Token()
    val slots = token as Slots
    slots.name = "OK"
    slots[-1] = 7
    return if (slots.get(-1) == 7) slots.name else "key"
}
