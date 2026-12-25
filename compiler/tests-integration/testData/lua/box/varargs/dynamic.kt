fun count(vararg xs: dynamic): Int = xs.size

fun box(): String {
    val s: dynamic = "abc"
    val stored = s.find(s, "b")
    val positions = arrayOf(1, 2)
    if (count(s.find(s, "b")) != 1 || count(*stored) != 1) return "ordinary"
    if (count(*s.byte(s, 2, 1)) != 0 || count(*s.find(s, "z")) != 1) return "arity"
    if (count(*s.find(s, "a"), null, *s.find(s, "b")) != 5) return "mixed"
    if (count(*s.byte(s, *positions)) != 2) return "trailing array"
    if (count(*s.byte(s, *arrayOf<Int>(1), 3)) != 3) return "leading array"
    return "OK"
}
