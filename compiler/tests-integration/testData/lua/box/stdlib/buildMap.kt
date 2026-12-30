private fun rejectsMutation(action: () -> Unit): Boolean {
    try {
        action()
    } catch (_: UnsupportedOperationException) {
        return true
    }
    return false
}

fun box(): String {
    val first: String
    val values: Map<String?, Int?> = buildMap {
        first = "a"
        put(first, 1)
        put(null, 2)
        put(first, 3)
        put("b", null)
    }
    if (first != "a" || values[first] != 3 || values[null] != 2 || !values.containsKey("b")) return "build"
    if (values.keys.joinToString() != "a, null, b") return "order"

    val mutable = values as MutableMap<String?, Int?>
    if (!rejectsMutation { mutable["a"] = 7 }) return "replace"
    if (!rejectsMutation { mutable.put("new", 7) }) return "put"
    if (!rejectsMutation { mutable.remove(null) }) return "remove"
    val iterator = mutable.entries.iterator()
    val entry = iterator.next()
    if (!rejectsMutation { entry.setValue(8) }) return "entry"
    if (!rejectsMutation { iterator.remove() }) return "iterator"
    if (!rejectsMutation { mutable.clear() }) return "clear"
    if (values.size != 3 || values[first] != 3) return "changed"

    val entryCount: Int
    val sized = buildMap(2) {
        put("a", 1)
        put("b", 2)
        entryCount = this.size
    }
    if (entryCount != 2 || sized != mapOf("a" to 1, "b" to 2)) return "capacity"
    val empty = buildMap<Int, Int>(0) {}
    if (!empty.isEmpty() || !rejectsMutation { (empty as MutableMap<Int, Int>)[0] = 1 }) return "empty"
    var called = false
    try {
        buildMap<Int, Int>(-1) { called = true }
        return "negative"
    } catch (_: IllegalArgumentException) {}
    return if (called) "invalid capacity invoked builder" else "OK"
}
