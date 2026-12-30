fun box(): String {
    val ascending = Comparator<Int> { a, b -> a.compareTo(b) }
    check(ascending.compare(1, 2) < 0)
    check(ascending.reversed().compare(1, 2) > 0)
    check(compareValues(2, 1) > 0)
    check(compareValues(1, null) > 0)
    check(compareValues(null, 1) < 0)
    check(compareValues<Int>(null, null) == 0)
    check(compareBy<String> { it.length }.thenBy { it }.compare("b", "a") > 0)
    check(naturalOrder<Int>().compare(2, 1) > 0)
    check(minOf(1, 3, 2) == 1)
    check(maxOf(1, 3, 2, 0) == 3)
    check(minOf("b", "a") == "a")
    check(minOf(1.0, Double.NaN).isNaN())
    check(maxOf(1.0, Double.NaN).isNaN())
    check(maxOf(1, 2, ascending.reversed()) == 1)
    check(nullsLast<Int>().compare(null, 2) > 0)
    return "OK"
}
