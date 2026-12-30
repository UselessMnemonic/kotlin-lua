fun box(): String {
    val words = listOf("a", "abc", "xyz", "x")
    check(words.maxBy { it.length } == "abc")
    check(words.minByOrNull { it.length } == "a")
    check(words.maxOf { it.length } == 3)
    val order = compareBy<String> { it.length }
    check(words.minWith(order) == "a" && words.maxWithOrNull(order) == "abc")
    check(words.maxOfWith(order) { it } == "abc")
    check(listOf('a', 'z').max() == 'z')
    check(listOf(1, -2).minOrNull() == -2)
    check(emptyList<Int>().maxOrNull() == null)
    try {
        emptyList<Int>().min()
        return "empty"
    } catch (_: NoSuchElementException) {}
    check(listOf(0.0, Double.NaN, 1.0).max().isNaN())
    check(1.0 / listOf(0.0, -0.0).min() == Double.NEGATIVE_INFINITY)
    return "OK"
}
