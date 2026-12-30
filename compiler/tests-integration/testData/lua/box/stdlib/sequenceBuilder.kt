private fun <T> Sequence<T>.consume(): String = buildString {
    for (element in this@consume) append(element).append(';')
}

fun box(): String {
    var calls = 0
    val values = sequence<Int?> {
        calls++
        yield(null)
        calls++
        yieldAll(emptyList())
        yieldAll(listOf(1, null))
        yieldAll(sequenceOf(2, 3))
        yieldAll(listOf(4).iterator())
        calls++
    }
    val first = values.iterator()
    if (calls != 0 || !first.hasNext() || !first.hasNext() || calls != 1) return "eager"
    if (first.next() != null || calls != 1) return "nullable"
    if (first.asSequence().consume() != "1;null;2;3;4;" || calls != 3) return "yieldAll"
    if (values.consume() != "null;1;null;2;3;4;" || calls != 6) return "restart"
    val broken = iterator<Int> {
        yield(42)
        throw IllegalArgumentException("stop")
    }
    if (broken.next() != 42) return "iterator"
    try {
        broken.hasNext()
        return "exception"
    } catch (_: IllegalArgumentException) {}
    try {
        broken.next()
        return "failed iterator"
    } catch (_: IllegalStateException) {}
    return "OK"
}
