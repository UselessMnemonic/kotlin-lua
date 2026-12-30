private fun total(range: IntProgression): Int {
    var sum = 0
    for (i in range) sum += i
    return sum
}

fun box(): String {
    val r = IntRange(1, 4)
    check(r.first == 1 && r.last == 4 && r.start == 1 && r.endInclusive == 4)
    check(r == IntRange(1, 4) && r.hashCode() == IntRange(1, 4).hashCode())
    check(1 in r && 5 !in r && r.toString() == "1..4")
    check(total(r) == 10 && total(IntRange.EMPTY) == 0)
    val stepped = IntProgression.fromClosedRange(10, 1, -2)
    check(stepped.last == 2 && total(stepped) == 30)
    val extreme = IntRange(Int.MAX_VALUE - 1, Int.MAX_VALUE).iterator()
    check(extreme.nextInt() == Int.MAX_VALUE - 1 && extreme.nextInt() == Int.MAX_VALUE)
    check(!extreme.hasNext())
    try {
        extreme.nextInt()
        return "exhaustion"
    } catch (_: NoSuchElementException) {}
    val chars = CharRange('a', 'c')
    check(chars.first == 'a' && chars.last == 'c' && 'b' in chars)
    val viaInterface: ClosedRange<Char> = chars
    check(viaInterface.start == 'a' && viaInterface.endInclusive == 'c')
    return "OK"
}
