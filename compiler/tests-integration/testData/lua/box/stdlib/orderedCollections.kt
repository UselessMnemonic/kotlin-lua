private class Key(val id: Int) {
    override fun hashCode(): Int = 1
    override fun equals(other: Any?): Boolean = other is Key && id == other.id
}

fun box(): String {
    val values = mutableMapOf<Int?, String?>(2 to "a", null to null, 2 to "b", 1 to null)
    if (values.size != 3 || values[2] != "b" || null !in values || !values.containsValue(null)) return "values"
    if (values.toString() != "{2=b, null=null, 1=null}") return "order"
    values.remove(2)
    values[2] = "new"
    if (values.keys.toString() != "[null, 1, 2]") return "reinsert"
    val it = values.entries.iterator()
    val entry = it.next()
    if (entry.key != null || entry.setValue("set") != null || values[null] != "set") return "entry"
    it.remove()
    if (null in values || values != mapOf(1 to null, 2 to "new")) return "remove"
    if (mapOf(1 to 2)[1] != 2 || !setOf("a").contains("a")) return "singletons"
    val seen = linkedSetOf<Int?>(2, null, 2, 1)
    if (seen != setOf(1, 2, null) || seen.toString() != "[2, null, 1]") return "set"
    val keys = LinkedHashMap<Key, Int>(0)
    for (i in 1..32) keys[Key(i)] = i
    for (i in 1..16) keys.remove(Key(i))
    for (i in 33..64) keys[Key(i)] = i
    var next = 17
    for ((key, value) in keys) {
        if (key.id != next || value != next || keys[Key(next)] != next) return "collision"
        next++
    }
    if (next != 65) return "size"
    return "OK"
}
