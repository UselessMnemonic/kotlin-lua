fun box(): String {
    val words = listOf("cat", "a", "bee", "aa", "e")
    val expected = listOf("a", "e", "aa", "cat", "bee")
    val byLength = compareBy<String> { it.length }
    if (words.sortedBy { it.length } != expected) return "stable sortedBy"
    if (words.sortedWith(byLength) != expected) return "comparator"
    if (words.sortedByDescending { it.length } != listOf("cat", "bee", "aa", "a", "e")) return "descending"
    val values = object : Iterable<String> {
        override fun iterator() = words.iterator()
    }
    if (values.sortedWith(byLength) != expected) return "non-collection"
    val mutable = words.toMutableList()
    mutable.sortBy { it.length }
    if (mutable != expected || words.first() != "cat") return "in-place"
    mutable.sortByDescending { it.length }
    if (mutable != words.sortedByDescending { it.length }) return "in-place descending"
    val nullable = listOf(2, null, 1, null, 3)
    if (nullable.sortedBy { it } != listOf(null, null, 1, 2, 3)) return "nullable"
    val numbers = mutableListOf(3, 1, 2, 1, 5, 0, 4)
    val ascending = numbers.sorted()
    numbers.sortDescending()
    if (numbers != listOf(5, 4, 3, 2, 1, 1, 0) || ascending.sortedDescending() != numbers) return "natural descending"
    numbers.sort()
    if (numbers != ascending || numbers != listOf(0, 1, 1, 2, 3, 4, 5)) return "natural"
    if (emptyList<Int>().sorted().isNotEmpty() || listOf(1).sortedBy { error("singleton") } != listOf(1)) return "small"
    return "OK"
}
