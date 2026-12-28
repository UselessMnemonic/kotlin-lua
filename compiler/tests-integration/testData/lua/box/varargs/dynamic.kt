import kotlin.lua.toWtf8

fun count(vararg xs: dynamic): Int = xs.size
fun floats(vararg values: Float) = values

fun box(): String {
    val s: dynamic = "abc".toWtf8()
    val b = "b".toWtf8()
    val stored = s.find(s, b)
    val positions = arrayOf(1, 2)
    if (count(s.find(s, b)) != 1 || count(*stored) != 1) return "ordinary"
    if (count(*s.byte(s, 2, 1)) != 0 || count(*s.find(s, "z".toWtf8())) != 1) return "arity"
    if (count(*s.find(s, "a".toWtf8()), null, *s.find(s, b)) != 5) return "mixed"
    if (count(*s.byte(s, *positions)) != 2) return "trailing array"
    if (count(*s.byte(s, *arrayOf<Int>(1), 3)) != 3) return "leading array"
    val scalar: dynamic = 16777217.0
    val values = floats(*scalar, *s.find(s, b))
    if (values.size != 3 || values[0] != 16777216f || values[2] != 2f) return "float spread"
    return "OK"
}
