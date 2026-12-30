fun box(): String {
    var reads = 0
    val source = sequenceOf(2, 3).onEach { reads++ }
    val sums = source.runningFoldIndexed(10) { index, sum, value -> sum + index + value }
    check(sums.first() == 10 && reads == 0)
    check(sums.take(2).toList() == listOf(10, 12) && reads == 1)
    check(sums.toList() == listOf(10, 12, 16) && reads == 3)

    val values = sequenceOf<Int?>(null, 4, null)
    check(values.runningReduceIndexed { index, acc, n -> (acc ?: 0) + (n ?: 0) + index }.toList() == listOf(null, 5, 7))
    check(emptySequence<Int>().runningReduce { a, b -> a + b }.none())
    check(emptySequence<Int>().scan(42) { a, b -> a + b }.single() == 42)
    return "OK"
}
