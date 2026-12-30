fun box(): String {
    val seen = mutableListOf<Int>()
    val values = sequenceOf(5, null, 8)
        .onEachIndexed { i, _ -> seen.add(i) }
        .filterIndexed { i, _ -> i != 0 }
        .mapIndexed { i, value -> if (value == null) i else value + i }
        .onEach { seen.add(it) }
        .mapIndexedNotNull { i, value -> if (i == 0) null else value }
    if (seen.isNotEmpty()) return "eager"
    repeat(2) {
        if (values.toList() != listOf(9)) return "transformation"
        if (seen != listOf(0, 1, 0, 2, 9)) return "order"
        seen.clear()
    }
    return "OK"
}
