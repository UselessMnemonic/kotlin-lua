private class Probe : AbstractList<Int>() {
    var reads = 0
    override val size: Int get() {
        reads++
        return 0
    }
    override fun get(index: Int): Int = error("invalid subscript")
}

fun box(): String {
    val list = listOf<Int?>(null, 2, 4, 2, null)
    val (a, b, c, d, e) = list
    if (a != null || b != 2 || c != 4 || d != 2 || e != null) return "components"
    if (list.first() != null || list.last() != null || !list.isNotEmpty()) return "nullable ends"
    if (list.getOrNull(-1) != null || list.getOrNull(list.size) != null) return "bounds"
    val probe = Probe()
    if (probe.getOrNull(-1) != null || probe.elementAtOrElse(0) { 7 } != 7 || probe.reads != 2) return "size reads"
    var calls = 0
    val fallback: (Int) -> Int = {
        calls++
        it
    }
    if (list.getOrElse(0, fallback) != null || calls != 0) return "null fallback"
    if (list.getOrElse(5, fallback) != 5 || calls != 1) return "missing fallback"
    if (list.last { it != null } != 2 || list.findLast { it == 4 } != 4) return "reverse"
    if (list.count() != 5 || list.count { it == null } != 2) return "count"
    var visited = 0
    val iterable = Iterable { list.iterator() }
    val first = iterable.first {
        visited++
        it != null
    }
    if (first != 2 || visited != 2) return "first"
    if (iterable.firstNotNullOf { it } != 2 || iterable.firstNotNullOfOrNull { if (it == 42) it else null } != null) return "firstNotNullOf"
    if (iterable.lastOrNull { it == 1 } != null || iterable.last() != null) return "last"
    if (iterable.single { it == 4 } != 4 || iterable.singleOrNull { it == 2 } != null) return "single"
    if (!iterable.any() || iterable.none() || !iterable.none { it == 5 } || 4 !in iterable) return "predicates"
    if (iterable.indexOf(2) != 1 || iterable.lastIndexOf(2) != 3 || iterable.indexOfFirst { it == 4 } != 2) return "search"
    if (iterable.elementAt(2) != 4 || iterable.elementAtOrElse(-2) { it } != -2) return "elementAt"
    if (iterable.count() != 5 || iterable.elementAtOrNull(5) != null) return "iterable size"
    if (emptyList<Int>().firstOrNull() != null || listOf<Int?>(null).single() != null) return "empty"
    try {
        emptyList<Int>().last()
        return "empty last"
    } catch (_: NoSuchElementException) {}
    try {
        iterable.single()
        return "not single"
    } catch (_: IllegalArgumentException) {}
    return "OK"
}
