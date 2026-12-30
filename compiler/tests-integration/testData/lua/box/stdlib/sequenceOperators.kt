fun box(): String {
    var visits = 0
    val left = sequenceOf(1, null, 2, 1).map { visits++; it }
    val right = mutableListOf(4)
    val combined = (left + 3 + right + arrayOf(5) + sequenceOf(6)).plusElement(7).asIterable()
    if (visits != 0) return "eager"
    right.add(9)
    if (combined.take(2) != listOf(1, null) || visits != 2) return "partial"
    if (combined.toList() != listOf(1, null, 2, 1, 3, 4, 9, 5, 6, 7)) return "combined"
    val single = (left - 1).minusElement(null)
    repeat(2) {
        if (single.toList() != listOf(2, 1)) return "single"
    }
    val removals = mutableListOf<Int?>(1)
    val removed = left - removals
    if (removed.toList() != listOf(null, 2)) return "iterable"
    removals.add(null)
    if (removed.toList() != listOf(2)) return "fresh"
    if ((left - arrayOf(2, null)).toList() != listOf(1, 1)) return "array"
    if ((left - sequenceOf(1, null)).toList() != listOf(2)) return "sequence"
    if ((left - emptySequence()).toList() != listOf(1, null, 2, 1)) return "empty"
    return "OK"
}
