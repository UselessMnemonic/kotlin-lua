private fun <T> consume(values: Sequence<T>): String = buildString {
    for (value in values) {
        append(value)
        append(';')
    }
}

private fun singlePass(values: Sequence<Int>): Boolean {
    if (consume(values) != "1;2;") return false
    try {
        values.iterator()
        return false
    } catch (_: IllegalStateException) {
        return true
    }
}

fun box(): String {
    val absent: Sequence<Int>? = null
    if (absent.orEmpty().iterator().hasNext() || sequenceOf<Int>().iterator().hasNext()) return "empty"
    val singleton = sequenceOf<String?>(null).iterator()
    if (!singleton.hasNext() || singleton.next() != null || singleton.hasNext()) return "singleton"
    try {
        singleton.next()
        return "exhausted"
    } catch (_: NoSuchElementException) {}
    if (consume(sequenceOf(1, null, 2)) != "1;null;2;") return "nullable"
    val source = arrayOf(1, 2)
    val view = source.asSequence()
    source[0] = 3
    if (consume(view) != "3;2;" || view.asSequence() !== view) return "array view"
    if (consume(intArrayOf(1, 2).asSequence()) != "1;2;") return "primitive array"
    if (!singlePass(listOf(1, 2).iterator().asSequence())) return "iterator"
    val values = listOf(1, 2).asSequence()
    if (!singlePass(values.constrainOnce()) || consume(values) != "1;2;") return "constrained"
    var count = 0
    val once = generateSequence { if (++count <= 2) count else null }
    if (count != 0 || !singlePass(once) || count != 3) return "one-shot generation"
    val generated = generateSequence(1) { if (it == 2) null else it + 1 }
    if (consume(generated) != "1;2;" || consume(generated) != "1;2;") return "reusable"
    var seeds = 0
    val lazy = generateSequence({ ++seeds }) { null }
    val iter = lazy.iterator()
    if (seeds != 0 || !iter.hasNext() || !iter.hasNext() || iter.next() != 1 || iter.hasNext()) return "lazy seed"
    if (consume(lazy) != "2;") return "new seed"
    if (consume(Sequence { listOf(3).iterator() }) != "3;") return "factory"
    return "OK"
}
