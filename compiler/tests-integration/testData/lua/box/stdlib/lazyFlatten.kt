fun box(): String {
    val nested = sequenceOf(emptySequence(), sequenceOf(null, "a"), emptySequence(), sequenceOf("b"))
    if (nested.flatten().toList() != listOf(null, "a", "b")) return "sequence"
    if (sequenceOf(emptyList(), listOf(1, 2), emptyList()).flatten().toList() != listOf(1, 2)) return "iterable"

    var calls = 0
    val mapped = sequenceOf(0, 1, 2).constrainOnce().map {
        calls++
        if (it == 0) emptyList() else listOf(it, -it)
    }.flatten()
    val iterator = mapped.iterator()
    if (calls != 0 || !iterator.hasNext() || !iterator.hasNext() || calls != 2) return "eager"
    if (iterator.next() != 1 || iterator.next() != -1 || calls != 2) return "inner"
    if (iterator.next() != 2 || iterator.next() != -2 || iterator.hasNext() || calls != 3) return "exhaustion"
    try {
        mapped.iterator()
        return "one-shot"
    } catch (_: IllegalStateException) {}

    val source = sequenceOf(1, 2)
    if (source.flatMap { listOf(it, -it) }.take(3).toList() != listOf(1, -1, 2)) return "flatMap"
    if (source.flatMap { sequenceOf(it, it) }.toList() != listOf(1, 1, 2, 2)) return "flatMap sequence"
    if (source.flatMapIndexed { i, v -> listOf(i, v) }.toList() != listOf(0, 1, 1, 2)) return "indices"
    if (source.flatMapIndexed { i, v -> sequenceOf(v - i) }.toList() != listOf(1, 1)) return "indexed sequence"
    val dest = mutableListOf(9)
    if (source.flatMapTo(dest) { listOf(it) } !== dest) return "destination"
    source.flatMapTo(dest) { sequenceOf(-it) }
    source.flatMapIndexedTo(dest) { i, v -> listOf(i + v) }
    source.flatMapIndexedTo(dest) { i, v -> sequenceOf(i - v) }
    if (dest != listOf(9, 1, 2, -1, -2, 1, 3, -1, -1)) return "destination values"

    val unique = sequenceOf(null, 2, null, 1, 2).distinct()
    if (unique.toList() != listOf(null, 2, 1) || unique.count() != 3) return "distinct"
    var selected = 0
    val byKey = sequenceOf("a", "b", "cd", "ef").distinctBy {
        selected++
        if (it.length == 1) null else it.length
    }
    if (selected != 0 || byKey.take(2).toList() != listOf("a", "cd") || selected != 3) return "keys"
    return "OK"
}
