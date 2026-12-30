fun box(): String {
    val list = emptyList<Int>()
    if (list.iterator() !== list.listIterator(0) || list.iterator() !== emptySet<Int>().iterator()) return "iterator"
    if (list.subList(0, 0) !== list || list.hashCode() != 1 || 1 in list || list.indexOf(1) != -1) return "list"
    if (emptyMap<Int, Int>().values !== list || emptyMap<Int, Int>().keys !== emptySet<Int>()) return "map views"
    try {
        list.listIterator(1)
        return "iterator index"
    } catch (_: IndexOutOfBoundsException) {}
    try {
        list[0]
        return "index"
    } catch (_: IndexOutOfBoundsException) {}
    return "OK"
}
