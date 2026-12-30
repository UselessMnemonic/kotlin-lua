@OptIn(ExperimentalUnsignedTypes::class)
fun box(): String {
    val items = arrayOf(null, "b", null, "d", null)
    val head = items.take(3)
    val tail = items.takeLast(3)
    items[1] = "changed"
    items[3] = null
    if (head != listOf(null, "b", null) || tail != listOf(null, "d", null)) return "snapshot"
    if (items.dropWhile { it == null } != listOf("changed", null, null, null)) return "nullable drop"
    if (items.takeLastWhile { it == null } != listOf(null, null, null)) return "nullable tail"

    val values = intArrayOf(1, 2, 3, 4)
    var visited = 0
    val prefix = values.dropLastWhile { visited = 10 * visited + it; it > 2 }
    if (visited != 432 || prefix != listOf(1, 2)) return "backward"
    visited = 0
    val start = values.takeWhile { visited = 10 * visited + it; it < 3 }
    if (visited != 123 || start != listOf(1, 2)) return "forward"
    if (values.take(Int.MAX_VALUE) != values.asList() || values.dropLast(Int.MAX_VALUE).isNotEmpty()) return "large"
    if (intArrayOf().takeLastWhile { error("empty") }.isNotEmpty()) return "empty"
    val unsigned = uintArrayOf(1u, UInt.MAX_VALUE, 3u)
    if (unsigned.drop(1) != listOf(UInt.MAX_VALUE, 3u) || unsigned.dropLast(2) != listOf(1u)) return "unsigned"
    try {
        unsigned.takeLast(-1)
        return "negative count"
    } catch (_: IllegalArgumentException) {}
    return "OK"
}
