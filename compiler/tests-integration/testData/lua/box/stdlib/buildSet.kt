private fun rejectsMutation(operation: () -> Unit): Boolean {
    try {
        operation()
    } catch (_: UnsupportedOperationException) {
        return true
    }
    return false
}

fun box(): String {
    var calls = 0
    val values: Set<Int?> = buildSet {
        calls++
        add(null)
        add(3)
        add(3)
        add(1)
    }
    if (calls != 1 || values.toList() != listOf(null, 3, 1)) return "build"
    val mutable = values as MutableSet<Int?>
    if (!rejectsMutation { mutable.add(7) }) return "add"
    if (!rejectsMutation { mutable.remove(3) }) return "remove"
    val iterator = mutable.iterator()
    iterator.next()
    if (!rejectsMutation { iterator.remove() }) return "iterator"
    if (!rejectsMutation { mutable.clear() }) return "clear"
    if (values.toList() != listOf(null, 3, 1)) return "changed"
    val sized = buildSet(2) {
        add("a")
        add("b")
    }
    if (sized != setOf("b", "a")) return "capacity"
    val empty = buildSet<Int>(0) {}
    if (!empty.isEmpty() || !rejectsMutation { (empty as MutableSet<Int>).add(4) }) return "empty"
    try {
        buildSet<Int>(-1) { calls++ }
        return "negative"
    } catch (_: IllegalArgumentException) {}
    return if (calls == 1) "OK" else "invalid capacity invoked builder"
}
