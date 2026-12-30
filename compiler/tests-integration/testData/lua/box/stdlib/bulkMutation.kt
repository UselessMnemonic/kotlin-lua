fun box(): String {
    val source = arrayOf<Int?>(1, null, 3, null)
    val view = source.asList()
    source[0] = 9
    if (view[0] != 9 || view[3] != null) return "view"

    val list = mutableListOf<Int?>(1, 2, null, 2, 3, null)
    var visits = 0
    val other = Iterable {
        visits++
        listOf(2, null).iterator()
    }
    if (!list.removeAll(other) || list != listOf(1, 3) || visits != 1) return "remove iterable"
    list.addAll(source)
    if (!list.retainAll(other) || list != listOf(null, null) || visits != 2) return "retain iterable"
    if (list.removeAll(emptyArray<Int?>()) || !list.removeAll(arrayOf<Int?>(null))) return "remove array"
    if (list.isNotEmpty() || list.retainAll(emptyArray<Int?>())) return "retain empty"
    list.addAll(source)
    if (!list.retainAll(arrayOf<Int?>(9, null)) || list != listOf(9, null, null)) return "retain array"

    val set = linkedSetOf<Int?>(1, 2, 3, null)
    if (!set.removeAll(sequenceOf<Int?>(2, null)) || set != setOf(1, 3)) return "remove sequence"
    if (!set.retainAll(sequenceOf<Int?>(3)) || set != setOf(3)) return "retain sequence"
    if (!set.retainAll(emptySequence<Int?>()) || set.isNotEmpty()) return "retain none"
    return "OK"
}
