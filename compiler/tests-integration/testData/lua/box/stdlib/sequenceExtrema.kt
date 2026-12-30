fun box(): String {
    var seen = 0
    val words = sequenceOf("a", "abc", "xyz", "x").constrainOnce()
    check(words.maxBy { seen++; it.length } == "abc")
    check(seen == 4)
    check(sequenceOf("x").minBy { error("singleton") } == "x")
    check(sequenceOf(2, -1, 4).minOf { it * 2 } == -2)
    check(sequenceOf('a', 'z').maxWith(reverseOrder()) == 'a')
    check(sequenceOf(1, 3).maxOfWithOrNull(naturalOrder<Int>()) { -it } == -1)
    check(emptySequence<Int>().minOrNull() == null)
    try {
        emptySequence<Int>().max()
        return "empty"
    } catch (_: NoSuchElementException) {}
    check(sequenceOf(1.0, Double.NaN).max().isNaN())
    check(1.0 / sequenceOf(-0.0, 0.0).max() == Double.POSITIVE_INFINITY)
    return "OK"
}
