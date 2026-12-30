fun box(): String {
    val pair = "left" to "right"
    val (first, second) = pair
    check(first == "left" && second == "right")
    check(pair.toList() == listOf(first, second))
    check(pair == Pair(first, second) && pair.hashCode() == Pair(first, second).hashCode())
    check(pair.toString() == "(left, right)")
    val triple = Triple(1, null, 3)
    check(triple.toList() == listOf(1, null, 3))
    check(triple.copy(third = 4).third == 4)
    check(triple.toString() == "(1, null, 3)")
    return "OK"
}
