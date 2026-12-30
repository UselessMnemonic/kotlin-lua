private class Key(val id: Int) {
    override fun equals(other: Any?): Boolean = other is Key && id == other.id
    override fun hashCode(): Int = 1
}

fun box(): String {
    val input = mutableListOf<Int?>(3, null, 2, 3, null, 1)
    val expected = listOf(3, null, 2, 1)
    val snapshot = input.toSet()
    val mutable = input.toMutableSet()
    if (snapshot.toList() != expected || mutable.toList() != expected) return "ordered snapshots"
    if (input.toHashSet() != hashSetOf(1, 2, 3, null)) return "hash snapshot"
    input.clear()
    mutable.remove(null)
    mutable.add(null)
    if (snapshot.toList() != expected || mutable.toList() != listOf(3, 2, 1, null)) return "independence"
    val nullable: Set<Int>? = null
    if (nullable.orEmpty() != emptySet<Int>() || snapshot.orEmpty() !== snapshot) return "orEmpty"
    if (setOfNotNull<Int>(null).isNotEmpty() || setOfNotNull(null, 2, 1, null, 2).toList() != listOf(2, 1)) return "notNull"
    if (listOf<Int?>(null).toSet() != setOf<Int?>(null)) return "singleton"
    if (Iterable { emptyList<Int>().iterator() }.toSet().isNotEmpty()) return "empty"
    val first = Key(1)
    val second = Key(2)
    val keys = listOf(first, second, Key(1), Key(2))
    val distinct = keys.distinct()
    if (distinct.size != 2 || distinct[0] !== first || distinct[1] !== second) return "distinct"
    if (keys.distinctBy { it.id }[0] !== first) return "distinctBy"
    var visits = 0
    val other = Iterable {
        visits++
        listOf(2, null, 4).iterator()
    }
    if ((snapshot union other).toList() != listOf(3, null, 2, 1, 4)) return "union"
    if ((snapshot intersect other).toList() != listOf(null, 2)) return "intersect"
    if ((snapshot subtract other).toList() != listOf(3, 1)) return "subtract"
    if (visits != 3) return "iteration count"
    return "OK"
}
