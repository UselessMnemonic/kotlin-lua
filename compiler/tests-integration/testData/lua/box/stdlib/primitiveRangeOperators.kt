private var trace = ""

private fun bound(i: Int): Int {
    trace += i
    return i
}

fun box(): String {
    val r = bound(1)..bound(4)
    check(r.first == 1 && r.last == 4 && trace == "14")
    val s = bound(2)..<bound(5)
    check(s == IntRange(2, 4) && trace == "1425")
    val extreme = Int.MIN_VALUE..<Int.MIN_VALUE
    check(extreme.isEmpty())
    val chars = 'a'..<'c'
    check(chars == CharRange('a', 'b'))
    val empty = 'a'..<'\u0000'
    check(empty.isEmpty())
    val longs = 1L..3L
    check(longs == LongRange(1L, 3L))
    var sum = 0L
    for (x in LongRange(1L, 3L)) sum += x
    check(sum == 6L)
    return "OK"
}
