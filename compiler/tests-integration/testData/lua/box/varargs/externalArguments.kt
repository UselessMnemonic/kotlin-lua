import kotlin.lua.*

external object math {
    @LuaStatic fun abs(value: Int): Int
}

external fun select(index: LuaString, first: Int = definedExternally, last: Int? = definedExternally, vararg tail: Int): Int
external fun tonumber(text: LuaString, radix: Int = definedExternally): Int?

private var order = 0
private fun record(n: Int): Int {
    order = order * 10 + n
    return n
}

fun box(): String {
    val abs = math::abs
    val count = "#".toWtf8()
    if (math.abs(-3) != 3 || abs(-4) != 4) return "static"
    if (select(count) != 0 || select(count, 1) != 1) return "trailing"
    if (select(count, last = null) != 2 || select(count, 1, null) != 2) return "nil"
    if (select(count, last = record(1), first = record(2)) != 2 || order != 12) return "order"
    if (select(count, tail = intArrayOf()) != 0 || select(count, tail = intArrayOf(7, 8)) != 4) return "spread"
    if (select(count, 1, null, 3, 4) != 4) return "tail"
    val parse: (LuaString) -> Int? = ::tonumber
    if (parse("43".toWtf8()) != 43 || tonumber("10".toWtf8(), 2) != 2) return "adapted"
    return "OK"
}
