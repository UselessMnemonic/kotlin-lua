private class Key(val id: Int) {
    override fun equals(other: Any?): Boolean = other is Key && id == other.id
    override fun hashCode(): Int = 0
}

fun box(): String {
    val source = arrayOf<Int?>(3, null, 2, 3, null)
    val list = source.toList()
    val mutable = source.toMutableList()
    val set = source.toSet()
    val writable = source.toMutableSet()
    val hash = source.toHashSet()
    source[0] = 9
    mutable[1] = 8
    writable.remove(null)
    if (list != listOf(3, null, 2, 3, null) || mutable != listOf(3, 8, 2, 3, null)) return "list copy"
    if (set.toList() != listOf(3, null, 2) || set != hash || writable != setOf(3, 2)) return "set copy"
    if (source.distinct() != listOf(9, null, 2, 3)) return "distinct"
    if (arrayOf<Int?>(null).toList() != listOf<Int?>(null) || emptyArray<Int>().toSet().isNotEmpty()) return "small"
    val key = Key(1)
    val keys = arrayOf(key, Key(1), Key(2))
    if (keys.distinct()[0] !== key || keys.distinctBy { it.id }[0] !== key) return "first identity"
    if ((source intersect listOf(null, 3)).toList() != listOf(null, 3)) return "intersect"
    if ((source subtract listOf(null, 3)).toList() != listOf(9, 2)) return "subtract"
    if ((source union listOf(null, 6)).toList() != listOf(9, null, 2, 3, 6)) return "union"

    val numbers = intArrayOf(4, 1, 4, 2)
    val other = Iterable { listOf(2, 4, 6).iterator() }
    if ((numbers intersect other).toList() != listOf(4, 2)) return "primitive intersect"
    if ((numbers subtract other).toList() != listOf(1)) return "primitive subtract"
    if ((numbers union other).toList() != listOf(4, 1, 2, 6)) return "primitive union"
    if (numbers.toList() != listOf(4, 1, 4, 2) || numbers.toSet().toList() != listOf(4, 1, 2)) return "primitive copy"
    if (numbers.distinctBy { it % 2 } != listOf(4, 1)) return "primitive distinctBy"
    if (booleanArrayOf(false, true, false).toHashSet() != setOf(true, false)) return "false"
    if (charArrayOf('a', 'a', 'b').toMutableSet().size != 2) return "char"
    return "OK"
}
