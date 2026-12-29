@file:OptIn(ExperimentalUnsignedTypes::class)

fun firstPositive(values: Array<Int>): Int {
    values.forEach { if (it > 0) return it }
    return -1
}

fun box(): String {
    val ints = intArrayOf(1, 2, 3)
    var seen = 0
    ints.forEachIndexed { index, value ->
        if (index == 0) ints[1] = 4
        seen += value
    }
    if (seen != 8 || ints.count { it > 2 } != 2) return "primitive traversal"
    if (!BooleanArray(0).all { false } || CharArray(0).any { true }) return "empty primitive"
    var matches = 0
    if (!uintArrayOf(0u, UInt.MAX_VALUE, 1u).any { matches++; it == UInt.MAX_VALUE } || matches != 2) return "unsigned"
    longArrayOf(9007199254740993L).forEach { if (it != 9007199254740993L) return "long" }
    val numbers = Array(5) { it + 1 }
    var sum = 0
    numbers.forEach { sum += it }
    if (sum != 15 || numbers.count { it > 2 } != 3) return "sum"
    var calls = 0
    if (!numbers.any { calls++; it == 2 } || calls != 2) return "any"
    if (numbers.all { calls++; it < 3 } || calls != 5) return "all"
    val empty = Array(0) { it }
    if (empty.any { true } || !empty.all { false }) return "empty"
    val values = arrayOfNulls<Int>(3)
    var visited = 0
    values.forEachIndexed { index, value ->
        if (index != visited) return "index"
        if (index == 0) values[1] = 42
        if (index == 1 && value != 42) return "mutation"
        visited++
    }
    return if (visited == 3 && firstPositive(numbers) == 1) "OK" else "FAIL"
}
