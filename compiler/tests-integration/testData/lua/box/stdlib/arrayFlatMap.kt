@file:OptIn(ExperimentalUnsignedTypes::class)

fun box(): String {
    val data = arrayOf(1, null, 3)
    val live = data.asIterable()
    data[2] = null
    if (live.toList() != listOf(1, null, null)) return "view"
    val target = mutableListOf<Int?>(-1)
    val result = data.flatMapIndexedTo(target) { index, value -> sequenceOf(index, value) }
    if (result !== target || result != listOf(-1, 0, 1, 1, null, 2, null)) return "indexed sequence"
    if (intArrayOf(1, 2).flatMap { listOf(it, -it) } != listOf(1, -1, 2, -2)) return "primitive"
    val unsigned = uintArrayOf(0u, UInt.MAX_VALUE)
    val appended = unsigned.flatMapTo(mutableListOf(2u)) { listOf(it) }
    if (appended != listOf(2u, 0u, UInt.MAX_VALUE)) return "unsigned"
    val mixed = arrayOf<Any?>(null, 2, "a", false, "b")
    if (mixed.filterIsInstance<String>() != listOf("a", "b")) return "filter"
    if (mixed.filterIsInstanceTo(mutableListOf<String?>()) != listOf(null, "a", "b")) return "nullable filter"
    val valid = arrayOf<Int?>(1, 2)
    val checked: Array<Int> = valid.requireNoNulls()
    if (checked !== valid) return "identity"
    try {
        data.requireNoNulls()
        return "accepted null"
    } catch (_: IllegalArgumentException) {}
    return "OK"
}
