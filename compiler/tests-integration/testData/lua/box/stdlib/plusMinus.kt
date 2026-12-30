fun box(): String {
    val source = mutableListOf<Int?>(1, null, 2, 1, null)
    val collection: Collection<Int?> = source
    val values = object : Iterable<Int?> {
        override fun iterator() = source.iterator()
    }
    val appended = listOf(1, null, 2, 1, null, 3)
    if (collection + 3 != appended || collection.plusElement(3) != appended) return "collection element"
    if (values + 3 != appended || values.plusElement(3) != appended) return "iterable element"

    val tail = arrayOf<Int?>(null, 3)
    val expected = listOf(1, null, 2, 1, null, null, 3)
    if (collection + tail != expected || values + tail != expected) return "array"
    if (collection + tail.toList() != expected || values + tail.toList() != expected) return "list"
    if (collection + tail.asSequence().constrainOnce() != expected) return "collection sequence"
    if (values + tail.asSequence().constrainOnce() != expected) return "iterable sequence"

    if (values - 1 != listOf(null, 2, 1, null)) return "first match"
    if (values.minusElement(null) != listOf(1, 2, 1, null)) return "first null"
    if (values - tail != listOf(1, 2, 1)) return "minus array"
    if (values - listOf(1) != listOf(null, 2, null)) return "minus list"
    if (values - sequenceOf(null, 1).constrainOnce() != listOf(2)) return "minus sequence"
    val snapshot = values - emptyList<Int?>()
    if (source != listOf(1, null, 2, 1, null)) return "modified source"
    val distinct = source.toSet()
    val union = listOf(1, null, 2, 3)
    if (distinct.plusElement(3).toList() != union || (distinct + tail).toList() != union) return "set append"
    if (distinct.minusElement(null).toList() != listOf(1, 2)) return "set remove"
    if ((distinct - tail.asSequence().constrainOnce()).toList() != listOf(1, 2)) return "set sequence"
    if (distinct.toList() != listOf(1, null, 2)) return "modified set"
    val mutable = mutableListOf<Int?>()
    mutable += 1
    mutable += listOf(null, 1)
    mutable += arrayOf(2, null)
    mutable += sequenceOf(3, 4)
    if (mutable != listOf(1, null, 1, 2, null, 3, 4)) return "plusAssign"
    mutable -= 1
    mutable -= listOf(null)
    mutable -= arrayOf(4)
    mutable -= sequenceOf(2)
    if (mutable != listOf(1, 3)) return "minusAssign"
    source.clear()
    if (snapshot != listOf(1, null, 2, 1, null)) return "snapshot"
    return "OK"
}
