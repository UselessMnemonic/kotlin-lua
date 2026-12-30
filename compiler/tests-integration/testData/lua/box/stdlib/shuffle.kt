import kotlin.random.Random

private class FirstIndex : Random() {
    var calls = 0
    override fun nextBits(bitCount: Int): Int = error("unexpected bit request")

    override fun nextInt(until: Int): Int {
        check(until > 0)
        calls++
        return 0
    }
}

fun box(): String {
    val original = listOf(1, null, 3, 4)
    val first = FirstIndex()
    check(original.shuffled(first) == listOf(null, 3, 4, 1))
    check(first.calls == 3 && original[0] == 1)
    val copy = original.toMutableList()
    copy.shuffle(FirstIndex())
    check(copy.removeFirst() == null && copy.removeLast() == 1)
    check(copy.removeFirstOrNull() == 3 && copy.removeLastOrNull() == 4)
    check(copy.removeFirstOrNull() == null && copy.removeLastOrNull() == null)
    try {
        copy.removeLast()
        return "empty list"
    } catch (_: NoSuchElementException) {}
    copy.shuffle()
    check(copy.randomOrNull() == null && copy.randomOrNull(first) == null)
    check(first.calls == 3)
    check(original.random(first) == 1 && listOf(7).random() == 7)
    check(listOf(7).shuffled() == listOf(7))

    var visited = 0
    val shuffled = original.asSequence().map { visited++; it }.shuffled(FirstIndex())
    check(visited == 0)
    check(shuffled.toList() == listOf(1, 4, 3, null) && visited == 4)
    check(sequenceOf(1).shuffled().single() == 1)
    return "OK"
}
