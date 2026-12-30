fun box(): String {
    val values: Iterable<Int?> = listOf(1, null, 3)
    val trace = mutableListOf<Int?>()
    if (values.onEach { trace.add(it) } !== values) return "onEach"
    if (values.onEachIndexed { i, value -> trace.add(i); trace.add(value) } !== values) return "onEachIndexed"
    if (trace != listOf(1, null, 3, 0, 1, 1, null, 2, 3)) return "order"
    val valid = listOf<Int?>(1, 2)
    val checked: List<Int> = valid.requireNoNulls()
    if (checked !== valid) return "list"
    val iterable: Iterable<Int?> = valid
    if (iterable.requireNoNulls() !== iterable) return "iterable"
    try {
        values.requireNoNulls()
        return "accepted null"
    } catch (_: IllegalArgumentException) {}
    return "OK"
}
