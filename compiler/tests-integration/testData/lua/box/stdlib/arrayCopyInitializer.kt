@file:OptIn(ExperimentalStdlibApi::class, ExperimentalUnsignedTypes::class)

fun box(): String {
    val source = arrayOf<String?>(null, "x", null)
    val visited = mutableListOf<Int>()
    val copy = source.copyOf(6) { index ->
        visited.add(index)
        if (index == 4) null else index.toString()
    }
    if (visited != listOf(3, 4, 5)) return "order"
    if (copy.toList() != listOf(null, "x", null, "3", null, "5")) return "holes"
    copy[1] = null
    if (source[1] != "x") return "alias"
    val truncated = source.copyOf(2) { return "truncation invoked initializer" }
    if (truncated.toList() != listOf(null, "x")) return "truncation"
    val unsigned = uintArrayOf(UInt.MAX_VALUE).copyOf(3) { it.toUInt() }
    if (unsigned.toList() != listOf(UInt.MAX_VALUE, 1u, 2u)) return "unsigned"
    try {
        intArrayOf(1).copyOf(-1) { return "negative invoked initializer" }
        return "accepted negative size"
    } catch (_: IllegalArgumentException) {}
    return "OK"
}
