private fun checkPairs() {
    val source: CharSequence = StringBuilder("a\u0000\u03A9")
    val zipped = source zip "xy"
    check(zipped.size == 2 && zipped[0].first == 'a' && zipped[1].first == '\u0000' && zipped[1].second == 'y')
    var calls = 0
    val transformed = "az".zip(source) { a, b -> calls++; a.code - b.code }
    check(calls == 2 && transformed[0] == 0 && transformed[1] == 'z'.code)
    check("".zip(source).isEmpty() && "x".zipWithNext().isEmpty())
    val adjacent = source.zipWithNext()
    check(adjacent.size == 2 && adjacent[1].first == '\u0000' && adjacent[1].second == '\u03A9')
    val deltas = source.zipWithNext { a, b -> b.code - a.code }
    check(deltas[0] == -97 && deltas[1] == 937)
}

private fun checkRunning() {
    val source: CharSequence = StringBuilder("abc")
    val sums = source.runningFold(1) { acc, c -> acc + c.code }
    check(sums.size == 4 && sums[0] == 1 && sums[3] == 295)
    check(source.scan(1) { acc, c -> acc + c.code } == sums)
    val indexed = source.runningFoldIndexed("") { i, acc, c -> acc + i + c }
    check(indexed[1] == "0a" && indexed[3] == "0a1b2c")
    check(source.scanIndexed("") { i, acc, c -> acc + i + c } == indexed)
    val reduced = source.runningReduce { _, c -> c }
    check(reduced.size == 3 && reduced[0] == 'a' && reduced[2] == 'c')
    val reducedIndexed = source.runningReduceIndexed { i, acc, _ -> acc + i }
    check(reducedIndexed[1] == 'b' && reducedIndexed[2] == 'd')
    check("".runningReduce { _, c -> c }.isEmpty())
    check("".scan(42) { _, _ -> 0 }[0] == 42)
}

private fun checkFlattening() {
    val source = StringBuilder("a\u0000")
    val view = source.asIterable()
    val indexed = source.withIndex()
    source.append('\u03A9')
    check(view.toList()[2] == '\u03A9')
    val entries = indexed.toList()
    check(entries[1].index == 1 && entries[1].value == '\u0000' && entries[2].value == '\u03A9')
    val flat = source.flatMap { listOf(it, null) }
    check(flat.size == 6 && flat[2] == '\u0000' && flat[3] == null && flat[4] == '\u03A9')
    val destination = arrayListOf('!')
    check(source.flatMapTo(destination) { listOf(it) } === destination && destination[2] == '\u0000')
    val codes = source.flatMapIndexed { i, c -> listOf(i, c.code) }
    check(codes[4] == 2 && codes[5] == 937)
    val output = mutableListOf<Int>()
    check(source.flatMapIndexedTo(output) { i, c -> listOf(i + c.code) } === output && output[2] == 939)
}

fun box(): String {
    checkPairs()
    checkRunning()
    checkFlattening()
    return "OK"
}
