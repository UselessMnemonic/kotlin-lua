@OptIn(ExperimentalUnsignedTypes::class)
fun box(): String {
    val xs = arrayOf(null, "a", null, "b", null)
    check(xs.first() == null && xs.last() == null && xs.lastIndex == 4)
    check(null in xs && xs.indexOf(null) == 0 && xs.lastIndexOf(null) == 4)
    check(xs.indexOfFirst { it != null } == 1 && xs.indexOfLast { it != null } == 3)
    var calls = 0
    check(xs.firstNotNullOf { calls++; it } == "a" && calls == 2)
    check(xs.findLast { it != null } == "b")
    check(xs.singleOrNull { it == null } == null && xs.single { it == "a" } == "a")
    check(xs.elementAtOrElse(4) { "bad" } == null && xs.elementAtOrElse(-1) { "bad" } == "bad")
    check(xs.elementAtOrNull(5) == null)
    try {
        xs.elementAt(xs.size)
        return "unchecked elementAt"
    } catch (_: IndexOutOfBoundsException) {}
    val empty = intArrayOf()
    check(empty.isEmpty() && empty.none() && !empty.any() && empty.firstOrNull() == null)
    try {
        empty.first()
        return "empty first"
    } catch (_: NoSuchElementException) {}
    val ints = intArrayOf(4, 2, 4)
    check(ints.count() == 3 && ints.indexOf(4) == 0 && ints.lastIndexOf(4) == 2)
    check(ints.none { it < 0 } && ints.last { it < 4 } == 2)
    try {
        ints.single()
        return "multiple"
    } catch (_: IllegalArgumentException) {}
    check(charArrayOf('a').single() == 'a')
    check(booleanArrayOf(false).first() == false)
    val uints = uintArrayOf(1u, UInt.MAX_VALUE)
    check(uints.any() && uints.firstOrNull() == 1u && uints.last() == UInt.MAX_VALUE)
    check(uints.lastIndexOf(1u) == 0 && uints.indexOf(UInt.MAX_VALUE) == 1)
    return "OK"
}
