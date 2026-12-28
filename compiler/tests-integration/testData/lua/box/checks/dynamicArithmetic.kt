import kotlin.lua.toWtf8

fun box(): String {
    val a: dynamic = -7
    val b: dynamic = 2
    if (a / b != -3.5 || a % b != 1) return "Lua division"
    if (-a + b * 3 != 13 || (a - b) * b != -18) return "precedence"
    if (b + UInt.MAX_VALUE != 4294967297.0) return "unsigned"
    val s: dynamic = "abc".toWtf8()
    if (s.find(s, "bc".toWtf8()) + s.find(s, "ab".toWtf8()) != 3) return "results"
    return "OK"
}
