import kotlin.lua.toWtf8

class Probe {
    var calls = 0
    fun tick(): dynamic {
        calls++
        return "right"
    }
}

fun truth(value: dynamic): Boolean = value
fun fallback(value: dynamic): dynamic = value ?: "default"

fun box(): String {
    val zero: dynamic = 0
    val empty: dynamic = "".toWtf8()
    val no: dynamic = false
    val absent: dynamic = null
    if (!zero || !empty || no || absent) return "condition"
    if (!truth(empty) || truth(absent) || truth(no)) return "boolean"
    if (fallback(no) != false || fallback(absent) != "default") return "elvis"
    val p = Probe()
    val s: dynamic = "abc".toWtf8()
    val lazy: dynamic = zero || s.missing()
    if (lazy != 0) return "eager lookup"
    val first: dynamic = absent || s.find(s, "bc".toWtf8())
    if (first != 2) return "right call"
    if (no && p.tick()) return "and"
    if (!(zero || p.tick()) || p.calls != 0) return "or"
    val selected: dynamic = absent || p.tick()
    val other: dynamic = empty && p.tick()
    if (selected != "right" || other != "right" || p.calls != 2) return "selected"
    var condition: dynamic = 0
    while (condition) condition = false
    return "OK"
}
