private fun references(): String {
    val items = arrayOf<Int?>(2, null, 4, 1, null)
    val byKey = items.associateBy({ it?.rem(2) }, { it?.plus(1) })
    if (byKey.keys.toList() != listOf(0, null, 1) || byKey[0] != 5 || byKey[null] != null) return "associateBy"
    val target = linkedMapOf<Int?, Int?>(-1 to 3)
    if (items.associateTo(target) { it to it } !== target || target.size != 5) return "associateTo"
    val groups = items.groupBy { it?.rem(2) }
    if (groups[null] != listOf(null, null) || groups[0] != listOf(2, 4)) return "groupBy"
    val destination = linkedMapOf(false to mutableListOf<Int?>(0))
    if (items.groupByTo(destination) { it == null } !== destination) return "groupByTo"
    if (destination[false] != listOf(0, 2, 4, 1) || destination[true] != listOf(null, null)) return "append"
    val (present, missing) = items.partition { it != null }
    if (present != listOf(2, 4, 1) || missing != listOf(null, null)) return "partition"
    if (items.zip(arrayOf("a", "b")) != listOf(2 to "a", null to "b")) return "zip"
    val labels = Iterable { listOf(1, 2, 3, 4, 5, 6).iterator() }
    val zipped = items.zip(labels) { a, b -> a?.plus(b) }
    if (zipped != listOf(3, null, 7, 5, null)) return "zip iterable"
    return "OK"
}

@OptIn(ExperimentalUnsignedTypes::class)
private fun primitives(): String {
    val input = intArrayOf(1, 2, 3, 2)
    val seen = input.associate { it % 2 to it }
    if (seen != mapOf(1 to 3, 0 to 2)) return "associate"
    if (input.groupBy({ it % 2 }, { it * 2 })[0] != listOf(4, 4)) return "groupBy primitive"
    if (input.zip(intArrayOf(5, 4)) { a, b -> a - b } != listOf(-4, -2)) return "zip primitive"
    if (input.zip(emptyArray<String>()).isNotEmpty()) return "empty zip"
    val flags = booleanArrayOf(false, true, false).partition { it }
    if (flags.first != listOf(true) || flags.second != listOf(false, false)) return "false"
    val unsigned = uintArrayOf(0u, UInt.MAX_VALUE, 0u)
    if (unsigned.associateWith { it.toInt() }[UInt.MAX_VALUE] != -1) return "unsigned associateWith"
    if (unsigned.groupBy { it == 0u }[true] != listOf(0u, 0u)) return "unsigned groupBy"
    if (unsigned.zip(uintArrayOf(1u, 2u)) { a, b -> a + b } != listOf(1u, 1u)) return "unsigned zip"
    return "OK"
}

fun box(): String {
    val result = references()
    return if (result == "OK") primitives() else result
}
