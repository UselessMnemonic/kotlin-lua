@file:OptIn(ExperimentalUnsignedTypes::class)

fun box(): String {
    val values = arrayOf(1, null, 2, null)
    val list = values.reversed()
    val copy = values.reversedArray()
    values.reverse(0, 3)
    if (values.toList() != listOf(2, null, 1, null)) return "range"
    values.reverse()
    if (list != listOf(null, 2, null, 1) || values.toList() != listOf(null, 1, null, 2)) return "nullable"
    values[1] = 7
    if (copy.toList() != list || list[1] != 2) return "snapshot"
    val unsigned = uintArrayOf(UInt.MAX_VALUE, 0u, 1u, 2u)
    unsigned.reverse(1, 3)
    if (unsigned.reversedArray().toList() != listOf(2u, 0u, 1u, UInt.MAX_VALUE)) return "unsigned"
    try {
        unsigned.reverse(-1, 0)
        return "bounds"
    } catch (_: IndexOutOfBoundsException) {}
    try {
        values.reverse(2, 1)
        return "order"
    } catch (_: IllegalArgumentException) {}
    return "OK"
}
