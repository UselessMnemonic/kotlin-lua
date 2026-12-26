fun firstPositive(values: Array<Int>): Int {
    values.forEach { if (it > 0) return it }
    return -1
}

fun box(): String {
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
