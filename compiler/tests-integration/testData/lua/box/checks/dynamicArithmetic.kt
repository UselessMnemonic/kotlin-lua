import kotlin.lua.toUtf8

fun box(): String {
    val a: dynamic = -7
    val b: dynamic = 2
    if (a / b != -3.5 || a % b != 1) return "Lua division"
    if (-a + b * 3 != 13 || (a - b) * b != -18) return "precedence"
    if (b + UInt.MAX_VALUE.toDouble() != 4294967297.0) return "unsigned"
    val s: dynamic = "abc".toUtf8()
    if (s.find(s, "bc".toUtf8()) + s.find(s, "ab".toUtf8()) != 3) return "results"
    return "OK"
}
