private fun references(): String {
    val items = arrayOf<Int?>(2, null, 4, null)
    if (items.map { it?.plus(1) } != listOf(3, null, 5, null)) return "map"
    if (items.filter { it == null } != listOf(null, null)) return "filter"
    if (items.mapIndexedNotNull { i, x -> x?.plus(i) } != listOf(2, 6)) return "mapIndexedNotNull"
    if (items.filterIndexed { i, _ -> i >= 2 } != listOf(4, null)) return "filterIndexed"
    if (items.filterNotNull() != listOf(2, 4)) return "filterNotNull"
    val destination = mutableListOf<Int?>(9)
    if (items.mapTo(destination) { it } !== destination || destination != listOf(9, 2, null, 4, null)) return "mapTo"
    if (items.filterNotTo(destination) { it == null } !== destination || destination.size != 7) return "filterNotTo"
    val indexed = items.withIndex().iterator()
    if (indexed.next().value != 2 || indexed.next().value != null || indexed.next().index != 2) return "withIndex"
    if (items.foldIndexed(0) { i, sum, x -> sum + (x ?: i) } != 10) return "foldIndexed"
    if (items.reduceRight { x, acc -> (x ?: 0) + (acc ?: 0) } != 6) return "reduceRight"
    val visited = items.mapIndexed { i, x ->
        if (i == 0) items[2] = 7
        x
    }
    if (visited != listOf(2, null, 7, null)) return "mutation"
    return "OK"
}

private fun primitives(): String {
    val numbers = intArrayOf(1, 2, 3)
    if (numbers.mapIndexed { i, x -> x + i } != listOf(1, 3, 5)) return "mapIndexed"
    if (numbers.foldRight(0) { x, acc -> 10 * acc + x } != 321) return "foldRight"
    if (numbers.reduceIndexed { i, acc, x -> acc + i * x } != 9) return "reduceIndexed"
    if (numbers.reduceRightIndexed { i, x, acc -> i + x - acc } != 1) return "reduceRightIndexed"
    if (booleanArrayOf(false, true, false).filterNot { it } != listOf(false, false)) return "boolean"
    if (charArrayOf('a', 'b').map { it.code } != listOf(97, 98)) return "char"
    if (intArrayOf().reduceOrNull { a, b -> a + b } != null) return "empty"
    try {
        intArrayOf().reduce { a, b -> a + b }
        return "empty reduce"
    } catch (_: UnsupportedOperationException) {}
    return "OK"
}

@OptIn(ExperimentalUnsignedTypes::class)
private fun unsigned(): String {
    val values = uintArrayOf(1u, 2u, UInt.MAX_VALUE)
    if (values.map { it.toInt() } != listOf(1, 2, -1)) return "unsigned map"
    if (values.filterIndexed { i, _ -> i != 1 } != listOf(1u, UInt.MAX_VALUE)) return "unsigned filter"
    if (values.reduce { a, b -> a + b } != 2u) return "unsigned reduce"
    if (uintArrayOf().reduceOrNull { a, b -> a + b } != null) return "unsigned empty"
    return "OK"
}

fun box(): String {
    val first = references()
    if (first != "OK") return first
    val second = primitives()
    if (second != "OK") return second
    return unsigned()
}
