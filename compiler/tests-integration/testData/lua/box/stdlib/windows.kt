fun box(): String {
    val items = listOf(1, null, 3, null, 5)
    val windows = listOf(listOf(1, null, 3), listOf(3, null, 5), listOf(5))
    if (items.windowed(3, 2, true) != windows) return "indexed"
    if (items.windowed(3, 2, true) { it.toList() } != windows) return "indexed transform"
    val source = object : Iterable<Int?> {
        override fun iterator() = items.iterator()
    }
    if (source.windowed(3, 2, true) != windows) return "ring"
    if (source.chunked(2) != listOf(listOf(1, null), listOf(3, null), listOf(5))) return "chunks"
    if (source.chunked(2) { it.first() } != listOf(1, 3, 5)) return "transform"
    if (source.windowed(2, 3, true) { it.last() } != listOf(null, 5)) return "gaps"
    if (source.chunked(Int.MAX_VALUE).single() != items) return "large"
    if (emptySequence<Int>().windowed(3, 2).any()) return "empty"
    var reads = 0
    val lazy = generateSequence(0) { reads++; it + 1 }.windowed(3, 1) { it.sum() }
    if (reads != 0 || lazy.take(2).toList() != listOf(3, 6) || reads != 3) return "lazy"
    val expanded = generateSequence(0) { it + 1 }.take(1050).windowed(1025, 1000, true).toList()
    if (expanded.size != 2 || expanded[0][1024] != 1024 || expanded[1][0] != 1000 || expanded[1].size != 50) return "grow"
    try {
        sequenceOf(1).chunked(0)
        return "illegal size"
    } catch (_: IllegalArgumentException) {}
    return "OK"
}
