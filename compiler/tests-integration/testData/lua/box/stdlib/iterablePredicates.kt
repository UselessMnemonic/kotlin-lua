@OptIn(ExperimentalStdlibApi::class)
fun box(): String {
    val empty = emptyList<Int>()
    if (!empty.allDistinct() || !empty.allEqual() || !empty.isSorted()) return "empty"
    val singleton = listOf(1)
    if (!singleton.allDistinctBy { error("selector") } || !singleton.allEqualBy { error("selector") }) return "singleton"
    if (!listOf(null, 1, 2).allDistinct() || listOf(null, 1, null).allDistinct()) return "null distinct"
    if (!listOf(null, null).allEqual() || listOf(null, 1).allEqual()) return "null equality"

    val input = object : Iterable<String> {
        override fun iterator() = listOf("a", "b", "cc", "d").iterator()
    }
    var calls = 0
    if (input.allDistinctBy { calls++; it.length } || calls != 2) return "distinct selector"
    calls = 0
    if (input.allEqualBy { calls++; it.length } || calls != 3) return "equal selector"
    if (input.isSortedBy { it.length } || !input.isSortedWith(naturalOrder())) return "ordering"
    if (!listOf(1, 1, 3).isSorted() || !listOf(5, 3, 3).isSortedDescending()) return "ties"
    if (!listOf(null, 1, 3).isSortedBy { it } || !listOf(2, 1, null).isSortedByDescending { it }) return "null order"
    if (!listOf(Double.NaN, Double.NaN).allEqual()) return "nan equality"
    if (listOf(Double.NaN, Double.NaN).allDistinct()) return "nan distinct"
    if (listOf(0.0, -0.0).allEqual() || !listOf(0.0, -0.0).allDistinct()) return "signed zeros"
    return "OK"
}
