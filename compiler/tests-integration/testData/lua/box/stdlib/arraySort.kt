@file:OptIn(ExperimentalUnsignedTypes::class)

fun box(): String {
    val ints = intArrayOf(4, 3, 1, 2, 0)
    ints.sort(1, 4)
    if (ints.toList() != listOf(4, 1, 2, 3, 0)) return "range"
    val unsigned = uintArrayOf(0u, UInt.MAX_VALUE, 1u, 0x80000000u)
    val sorted = unsigned.sortedArrayDescending()
    if (sorted.toList() != listOf(UInt.MAX_VALUE, 0x80000000u, 1u, 0u) || unsigned[0] != 0u) return "unsigned"
    if (unsigned.toTypedArray().first() != 0u) return "typed"
    val rows = arrayOf("ab", "x", "cd", "y")
    rows.sortBy { it.length }
    if (rows.toList() != listOf("x", "y", "ab", "cd")) return "stable"
    rows.sortWith(compareByDescending { it.length }, 1, 4)
    if (rows.toList() != listOf("x", "ab", "cd", "y")) return "stable range"
    val floats = doubleArrayOf(Double.NaN, 0.0, -0.0, -1.0)
    floats.sort()
    if (floats[0] != -1.0 || 1.0 / floats[1] != Double.NEGATIVE_INFINITY || !floats[3].isNaN()) return "floating"
    try {
        ints.sortDescending(1, 6)
        return "bounds"
    } catch (_: IndexOutOfBoundsException) {}
    return "OK"
}
