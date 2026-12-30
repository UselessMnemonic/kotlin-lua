fun box(): String {
    var reads = 0
    val ordered = sequenceOf("ab", "x", "cd", "y").onEach { reads++ }.sortedBy { it.length }
    check(reads == 0)
    check(ordered.first() == "x" && reads == 4)
    check(ordered.toList() == listOf("x", "y", "ab", "cd") && reads == 8)

    reads = 0
    check(!sequenceOf(2, 1, 3).onEach { reads++ }.isSorted())
    check(reads == 2)
    val nullable = sequenceOf("b", null, "a").sortedBy { it }
    check(nullable.toList() == listOf(null, "a", "b"))
    check(nullable.isSortedBy { it })
    return "OK"
}
