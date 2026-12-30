private fun <T> Sequence<T>.consume(): String = buildString {
    for (element in this@consume) append(element).append(';')
}

fun box(): String {
    var generated = 0
    var mapped = 0
    val source = sequence {
        var i = 0
        while (true) {
            generated++
            yield(i++)
        }
    }
    val pipeline = source.filter { it % 2 == 0 }.map { mapped++; it * 10 }.drop(1).take(2)
    if (generated != 0 || mapped != 0) return "construction"
    if (pipeline.consume() != "20;40;" || generated != 5 || mapped != 3) return "short circuit"
    if (pipeline.consume() != "20;40;" || generated != 10 || mapped != 6) return "restart"
    if (source.take(0).iterator().hasNext() || generated != 10) return "empty"
    val values = sequenceOf(1, null, 2, 3)
    if (values.filter { it == null }.consume() != "null;") return "nullable"
    if (values.filterNotNull().filterNot { it == 2 }.consume() != "1;3;") return "filter"
    if (values.mapNotNull { if (it == null) null else it + 1 }.consume() != "2;3;4;") return "mapNotNull"
    val finite = sequenceOf(1, 2, 3, 4, 5)
    if (finite.dropWhile { it < 2 }.takeWhile { it < 4 }.consume() != "2;3;") return "while"
    if (finite.take(4).drop(1).take(2).drop(1).consume() != "3;") return "subsequence"
    if (finite.drop(1).drop(1).take(3).take(2).consume() != "3;4;") return "fusion"
    if (emptySequence<Int>().drop(1).take(2).iterator().hasNext()) return "empty sequence"
    try {
        finite.drop(-1)
        return "negative"
    } catch (_: IllegalArgumentException) {}
    return "OK"
}
