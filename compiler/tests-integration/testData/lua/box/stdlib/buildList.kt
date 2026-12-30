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
    val values = buildList {
        calls++
        add("a")
        add("b")
        add("a")
    }
    if (calls != 1 || values != listOf("a", "b", "a")) return "inference"
    val view: MutableList<String?>
    val sized = buildList<String?>(0) {
        add(null)
        addAll(values)
        view = subList(1, size)
        view[1] = null
    }
    if (sized != listOf(null, "a", null, "a")) return "sublist"
    if (!rejectsMutation { view.add("c") }) return "retained view"
    val mutable = sized as MutableList<String?>
    if (!rejectsMutation { mutable[0] = "x" }) return "set"
    if (!rejectsMutation { mutable.subList(0, 2).clear() }) return "new view"
    val cursor = mutable.listIterator()
    cursor.next()
    if (!rejectsMutation { cursor.remove() }) return "iterator"
    val empty = buildList<Int> {}
    if (empty !== buildList<Int>(4) {} || !rejectsMutation { (empty as MutableList<Int>).add(1) }) return "empty"
    try {
        buildList<Int>(-1) { calls++ }
        return "negative capacity"
    } catch (_: IllegalArgumentException) {}
    return if (calls == 1) "OK" else "invalid capacity invoked builder"
}
