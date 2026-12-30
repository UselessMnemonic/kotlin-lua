fun box(): String {
    val values = sequenceOf(3, 1, 2, 1)
    if (2 !in values || values.indexOf(1) != 1 || values.lastIndexOf(1) != 3) return "contains"
    if (values.indexOfFirst { it < 3 } != 1 || values.indexOfLast { it > 1 } != 2) return "index"
    if (values.first() != 3 || values.last() != 1 || values.single { it == 2 } != 2) return "elements"
    if (values.find { it > 1 } != 3 || values.findLast { it > 1 } != 2) return "find"
    if (values.singleOrNull() != null || values.singleOrNull { it == 1 } != null) return "multiple"
    if (values.firstNotNullOf { if (it == 2) "two" else null } != "two") return "firstNotNullOf"
    if (values.elementAt(2) != 2 || values.elementAtOrNull(4) != null) return "elementAt"
    val once = values.constrainOnce()
    if (once.elementAtOrElse(-1) { it } != -1 || once.first() != 3) return "negative"
    val empty = emptySequence<Int>()
    if (empty.firstOrNull() != null || empty.lastOrNull() != null || empty.reduceOrNull { a, b -> a + b } != null)
        return "empty"
    try {
        empty.first()
        return "exception"
    } catch (_: NoSuchElementException) {}

    var steps = 0
    if (!generateSequence { ++steps }.any { it == 3 } || steps != 3) return "short circuit"
    if (!values.all { it > 0 } || !values.none { it > 3 } || !empty.none()) return "predicates"
    if (values.count() != 4 || values.count { it == 1 } != 2) return "count"
    if (values.fold(1) { a, b -> a + b } != 8 || values.reduce { a, b -> a + b } != 7) return "fold"
    if (values.foldIndexed(0) { i, a, v -> a + i * v } != 8) return "foldIndexed"
    if (values.reduceIndexed { i, a, v -> a + i * v } != 11) return "reduceIndexed"
    var sum = 0
    values.forEachIndexed { i, v -> sum += i * v }
    if (sum != 8) return "forEachIndexed"

    val nullable = sequenceOf(1, null, 2)
    val list = nullable.toList()
    if (list.size != 3 || list[1] != null || list[2] != 2) return "toList"
    val mutable = values.toMutableList()
    mutable.add(4)
    if (mutable.size != 5 || mutable[4] != 4) return "toMutableList"
    if (nullable.joinToString("|") != "1|null|2") return "join"
    if (values.joinToString(limit = 2) { "[$it]" } != "[3], [1], ...") return "limit"
    return "OK"
}
