import kotlin.lua.*

external object math {
    @LuaStatic fun abs(value: Int): Int
}

external fun select(index: String, first: Int = definedExternally, last: Int? = definedExternally, vararg tail: Int): Int
external fun tonumber(text: String, radix: Int = definedExternally): Int?

private var order = 0
private fun record(n: Int): Int {
    order = order * 10 + n
    return n
}

fun box(): String {
    val abs = math::abs
    if (math.abs(-3) != 3 || abs(-4) != 4) return "static"
    if (select("#") != 0 || select("#", 1) != 1) return "trailing"
    if (select("#", last = null) != 2 || select("#", 1, null) != 2) return "nil"
    if (select("#", last = record(1), first = record(2)) != 2 || order != 12) return "order"
    if (select("#", tail = intArrayOf()) != 0 || select("#", tail = intArrayOf(7, 8)) != 4) return "spread"
    if (select("#", 1, null, 3, 4) != 4) return "tail"
    val parse: (String) -> Int? = ::tonumber
    if (parse("43") != 43 || tonumber("10", 2) != 2) return "adapted"
    return "OK"
}
