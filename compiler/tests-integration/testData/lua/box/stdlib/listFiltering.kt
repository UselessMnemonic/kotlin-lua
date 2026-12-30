fun box(): String {
    val values = listOf(1, 2, null, 4, 5)
    if (values.drop(2) != listOf(null, 4, 5) || values.take(3) != listOf(1, 2, null)) return "prefix"
    if (values.dropLast(2) != listOf(1, 2, null) || values.takeLast(3) != listOf(null, 4, 5)) return "suffix"
    if (values.drop(10).isNotEmpty() || values.takeLast(10) != values) return "large count"
    if (values.take(0).isNotEmpty() || values.dropLast(0) != values) return "zero count"
    try {
        return "negative count: " + values.take(-1).size
    } catch (_: IllegalArgumentException) {
    }

    var calls = 0
    if (values.dropWhile { calls++; it != null } != listOf(null, 4, 5) || calls != 3) return "dropWhile"
    if (values.takeWhile { it != null } != listOf(1, 2)) return "takeWhile"
    if (values.dropLastWhile { it != null } != listOf(1, 2, null)) return "dropLastWhile"
    if (values.takeLastWhile { it != null } != listOf(4, 5)) return "takeLastWhile"
    if (values.slice(3 downTo 1) != listOf(4, null, 2) || values.slice(1..2) != listOf(2, null)) return "slice"

    val mixed = listOf<Any?>(1, "a", null, "b")
    if (mixed.filterIsInstance<String>() != listOf("a", "b")) return "filterIsInstance"
    val output = mutableListOf("c")
    if (mixed.filterIsInstanceTo<String, MutableList<String>>(output) !== output || output != listOf("c", "a", "b")) {
        return "filterIsInstanceTo"
    }
    return "OK"
}
