fun box(): String {
    val values = sequenceOf(1, null, 2)
    val target = mutableListOf<Int?>(0)
    if (values.constrainOnce().toCollection(target) !== target || target.size != 4 || target[2] != null)
        return "destination"
    val source = arrayOf(1, 2)
    val snapshot = source.asSequence().toList()
    source[0] = 3
    if (snapshot[0] != 1 || !emptySequence<Int>().toList().isEmpty()) return "snapshot"
    val mutable = sequenceOf(1).toMutableList()
    mutable.add(2)
    if (mutable.size != 2 || mutable[1] != 2) return "mutable"

    val filtered = mutableListOf<Int?>()
    if (values.filterTo(filtered) { it == null } !== filtered) return "filterTo"
    values.filterNotTo(filtered) { it == null }
    values.filterIndexedTo(filtered) { index, _ -> index == 1 }
    values.filterNotNullTo(filtered)
    if (filtered.joinToString() != "null, 1, 2, null, 1, 2") return "filter"
    val strings = sequenceOf<Any?>("one", null, 2, "two").filterIsInstanceTo(mutableListOf<String>())
    if (strings.joinToString() != "one, two") return "instance"

    val mapped = mutableListOf<Int>(9)
    if (values.mapTo(mapped) { it ?: 0 } !== mapped) return "mapTo"
    values.mapIndexedTo(mapped) { i, value -> i + (value ?: 0) }
    values.mapNotNullTo(mapped) { it }
    values.mapIndexedNotNullTo(mapped) { i, value -> if (value == null) null else i + value }
    if (mapped.joinToString() != "9, 1, 0, 2, 1, 1, 4, 1, 2, 1, 4") return "map"

    val (present, missing) = values.constrainOnce().partition { it != null }
    if (present.joinToString() != "1, 2" || missing.size != 1 || missing[0] != null) return "partition"
    val (keys, items) = sequenceOf("a" to 1, "b" to null).constrainOnce().unzip()
    if (keys.joinToString() != "a, b" || items.joinToString() != "1, null") return "unzip"
    return "OK"
}
