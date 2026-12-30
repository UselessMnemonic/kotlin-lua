fun box(): String {
    val values = listOf(null, 2, 4, 4, 8)
    if (values.binarySearch(null) != 0) return "null"
    if (values.binarySearch(4) !in 2..3) return "duplicate"
    if (values.binarySearch(4, fromIndex = 3) != 3) return "from"
    if (values.binarySearch(4, toIndex = 2) != -3) return "to"
    if (values.binarySearch(7, 3, 3) != -4) return "empty range"
    if (values.binarySearch(10) != -6) return "after last"
    if (emptyList<Int>().binarySearch(0) != -1) return "empty list"

    val descending = listOf(9, 5, 1)
    if (descending.binarySearch(5, reverseOrder()) != 1) return "comparator"
    if (descending.binarySearch { 3.compareTo(it) } != -3) return "comparison"
    if (listOf("a", "ab", "abc").binarySearchBy(2) { it.length } != 1) return "selector"

    try {
        values.binarySearch(1, 2, 1)
        return "inverted"
    } catch (_: IllegalArgumentException) {}
    try {
        values.binarySearch(1, fromIndex = -1)
        return "negative"
    } catch (_: IndexOutOfBoundsException) {}
    try {
        values.binarySearch(1, toIndex = values.size + 1)
        return "too large"
    } catch (_: IndexOutOfBoundsException) {}
    return "OK"
}
