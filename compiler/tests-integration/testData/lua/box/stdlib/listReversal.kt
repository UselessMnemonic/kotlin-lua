fun box(): String {
    val source = mutableListOf<Int?>(1, null, 3, 4)
    val readOnly: List<Int?> = source
    val view = readOnly.asReversed()
    val copy = source.reversed()
    if (copy != listOf(4, 3, null, 1) || view != copy) return "initial"
    source.reverse()
    if (copy != source || view != listOf(1, null, 3, 4)) return "reverse"
    val mutable = source.asReversed()
    mutable[1] = 2
    mutable.add(0, null)
    if (source != listOf(4, 3, 2, 1, null) || view[0] != null) return "mutations"
    if (mutable.removeAt(0) != null || view.size != 4) return "remove"
    val iter = mutable.listIterator(1)
    if (iter.nextIndex() != 1 || iter.next() != 2) return "next"
    iter.add(5)
    if (iter.previous() != 5 || iter.nextIndex() != 2) return "previous"
    iter.remove()
    if (source != listOf(4, 3, 2, 1)) return "iterator remove"
    if (copy != listOf(4, 3, null, 1)) return "snapshot"
    return "OK"
}
