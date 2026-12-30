fun box(): String {
    val source = mutableListOf<Int?>(2, null, 4, null)
    val snapshot = source.toList()
    val copy = source.toMutableList()
    source.clear()
    copy[0] = 9
    if (snapshot != listOf(2, null, 4, null) || copy != listOf(9, null, 4, null)) return "snapshot"
    var visits = 0
    val iterable = Iterable {
        visits++
        snapshot.iterator()
    }
    if (iterable.toList() != snapshot || visits != 1) return "iterable"
    if (iterable.map { it?.plus(3) } != listOf(5, null, 7, null) || visits != 2) return "map"
    val mapped = iterable.mapIndexedNotNull { i, x -> x?.plus(i) }
    if (mapped != listOf(2, 6) || visits != 3) return "mapIndexedNotNull"
    if (iterable.filter { it == null } != listOf(null, null)) return "filter"
    if (iterable.filterIndexed { i, _ -> i > 1 } != listOf(4, null)) return "filterIndexed"
    val destination = mutableListOf(1)
    if (iterable.filterNotNullTo(destination) !== destination || destination != listOf(1, 2, 4)) return "destination"
    if (destination.fold(0) { acc, x -> acc * 10 + x } != 124) return "fold"
    if (destination.foldRight(0) { x, acc -> acc * 10 + x } != 421) return "foldRight"
    if (destination.reduce { acc, x -> acc - x } != -5) return "reduce"
    if (destination.reduceRight { x, acc -> x - acc } != 3) return "reduceRight"
    if (destination.reduceIndexed { i, acc, x -> acc + i * x } != 11) return "reduceIndexed"
    if (emptyList<Int>().reduceOrNull { _, _ -> 1 } != null) return "empty"
    try {
        emptyList<Int>().reduce { _, _ -> 0 }
        return "empty reduce"
    } catch (_: UnsupportedOperationException) {}
    val pairs = destination.mapIndexed { index, x -> index to x }.unzip()
    if (pairs.first != listOf(0, 1, 2) || pairs.second != destination) return "unzip"
    if (listOf(destination, listOf(8)).flatten() != listOf(1, 2, 4, 8)) return "flatten"
    val indexed = iterable.withIndex().iterator()
    if (indexed.next().index != 0 || indexed.next().value != null) return "withIndex"
    val all = mutableListOf<Int?>()
    all.addAll(snapshot.asSequence())
    all.addAll(arrayOf(8, null))
    if (all != listOf(2, null, 4, null, 8, null)) return "addAll"
    return "OK"
}
