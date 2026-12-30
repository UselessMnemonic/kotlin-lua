fun box(): String {
    val items = listOf(1, 2, 3)
    val pairs = items.zip(listOf("a", null))
    check(pairs == listOf(1 to "a", 2 to null))
    check(items.zip(arrayOf(4, 5)) { a, b -> a + b } == listOf(5, 7))
    check(items.zipWithNext() == listOf(1 to 2, 2 to 3))
    check(items.zipWithNext { a, b -> a * b } == listOf(2, 6))
    check(emptyList<Int>().zipWithNext().isEmpty())
    val groups = listOf(1, null, 2, null).partition { it != null }
    check(groups.first == listOf(1, 2) && groups.second == listOf(null, null))
    check(items.runningFold(10) { a, b -> a + b } == listOf(10, 11, 13, 16))
    check(items.scanIndexed(0) { i, a, b -> i + a + b } == listOf(0, 1, 4, 9))
    check(items.runningReduceIndexed { i, a, b -> i + a + b } == listOf(1, 4, 9))
    check(emptyList<Int>().runningReduce { a, b -> a + b }.isEmpty())
    check(items.flatMap { listOf(it, null) } == listOf(1, null, 2, null, 3, null))
    val destination = mutableListOf(0)
    val result = items.flatMapIndexedTo(destination) { index, item -> sequenceOf(index, item) }
    check(result === destination && result == listOf(0, 0, 1, 1, 2, 2, 3))
    return "OK"
}
