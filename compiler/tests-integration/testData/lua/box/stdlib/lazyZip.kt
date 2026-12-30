fun box(): String {
    var reads = 0
    var calls = 0
    val source = sequence {
        while (true) yield(++reads)
    }
    val zipped = sequenceOf(10, 20).zip(source) { a, b -> calls++; a + b }
    val iterator = zipped.iterator()
    if (reads != 0 || calls != 0) return "eager"
    if (!iterator.hasNext() || !iterator.hasNext() || calls != 0 || reads != 1) return "prefetch"
    if (iterator.next() != 11 || iterator.next() != 22 || iterator.hasNext()) return "zip"
    if (reads != 2 || calls != 2) return "past end"
    val pair = (sequenceOf(1, 2) zip sequenceOf<String?>(null)).single()
    if (pair.first != 1 || pair.second != null) return "shorter right"

    val words = sequenceOf("a", null, "c")
    val neighbors = words.zipWithNext().toList()
    if (neighbors.size != 2 || neighbors[0] != ("a" to null) || neighbors[1] != (null to "c")) return "adjacent"
    if (!sequenceOf(1).zipWithNext().none() || !emptySequence<Int>().zipWithNext().none()) return "small"
    val deltas = source.zipWithNext { a, b -> b - a }
    if (reads != 2 || deltas.take(2).toList() != listOf(1, 1) || reads != 5) return "lazy neighbors"
    val indexed = words.withIndex()
    if (indexed.elementAt(1) != IndexedValue(1, null) || indexed.first().index != 0) return "indices"
    return "OK"
}
