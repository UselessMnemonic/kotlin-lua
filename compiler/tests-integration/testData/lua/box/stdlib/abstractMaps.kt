private class Entry(override val key: Int?, override val value: String?) : Map.Entry<Int?, String?> {
    override fun equals(other: Any?): Boolean =
        other is Map.Entry<*, *> && other.key == key && other.value == value
    override fun hashCode(): Int = key.hashCode() xor value.hashCode()
}

private class Entries(private val data: List<Entry>) : AbstractSet<Entry>() {
    override val size: Int get() = data.size
    override fun iterator(): Iterator<Entry> = data.iterator()
}

private class Index(data: List<Entry>) : AbstractMap<Int?, String?>() {
    override val entries: Set<Map.Entry<Int?, String?>> = Entries(data)
}

fun box(): String {
    val empty = Index(emptyList())
    if (empty != mapOf<Int?, String?>() || emptyMap<Int?, String?>() != empty) return "empty map"
    if (empty.keys != setOf<Int?>() || emptySet<Int?>() != empty.keys) return "empty set"
    val index = Index(listOf(Entry(null, "a"), Entry(2, null)))
    if (null !in index || 2 !in index || 1 in index || index[null] != "a") return "keys"
    if (!index.containsValue(null) || !index.values.contains("a")) return "values"
    if (index.keys != Index(listOf(Entry(2, "b"), Entry(null, null))).keys) return "set equality"
    if (index != Index(listOf(Entry(2, null), Entry(null, "a")))) return "map equality"
    if (index == Index(listOf(Entry(3, null), Entry(null, "a")))) return "missing key"
    var entries = ""
    for ((key, value) in index) entries += "$key=$value;"
    if (entries != "null=a;2=null;" || index.toString() != "{null=a, 2=null}") return "iteration"
    return "OK"
}
