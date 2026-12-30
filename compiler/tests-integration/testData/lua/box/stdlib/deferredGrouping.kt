fun box(): String {
    val values = mutableListOf(1, 2)
    var iterators = 0
    var selections = 0
    val source = object : Iterable<Int> {
        override fun iterator(): Iterator<Int> {
            iterators++
            return values.iterator()
        }
    }
    val grouped = source.groupingBy { selections++; it % 2 }
    if (iterators != 0 || selections != 0) return "eager iterable"
    values.add(3)
    val counts = grouped.eachCount()
    if (iterators != 1 || selections != 3 || counts[1] != 2 || counts[0] != 1) return "first pass"
    values.add(4)
    val sums = grouped.fold(0) { sum, item -> sum + item }
    if (iterators != 2 || selections != 7 || sums[1] != 4 || sums[0] != 6) return "fresh traversal"

    val array = arrayOf<String?>("a", null, "b")
    val byValue = array.groupingBy { it }
    array[0] = null
    val frequencies = byValue.eachCount()
    if (frequencies[null] != 2 || frequencies["b"] != 1 || "a" in frequencies) return "array snapshot"

    var produced = 0
    val once = sequence {
        produced++
        yield("ab")
        produced++
        yield("c")
    }.constrainOnce()
    val byLength = once.groupingBy { it.length }
    if (produced != 0) return "eager sequence"
    val destination = mutableMapOf(2 to 3)
    if (byLength.eachCountTo(destination) !== destination) return "destination"
    if (produced != 2 || destination[2] != 4 || destination[1] != 1) return "sequence"
    try {
        byLength.eachCount()
        return "cached sequence"
    } catch (_: IllegalStateException) {}
    return "OK"
}
