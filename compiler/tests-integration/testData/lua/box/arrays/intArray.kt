fun sum(vararg values: Int): Int {
    var sum = 0
    for (n in values) sum += n
    return sum
}

fun kind(value: Any?): Int = when (value) {
    is IntArray -> 1
    is Array<*> -> 2
    else -> 0
}

fun bounds(values: IntArray): Int = try {
    values[values.size]
} catch (e: IndexOutOfBoundsException) {
    7
}

fun box(): String {
    val zeros = IntArray(3)
    if (zeros.size != 3 || zeros[2] != 0 || sum() != 0) return "zero"
    val numbers = IntArray(4) { it + 1 }
    for (i in numbers.indices) numbers[i] += 1
    var total = 0
    for ((i, n) in numbers.withIndex()) total += n + i
    if (total != 20 || sum(1, *numbers, 6) != 21) return "loop"
    val values = intArrayOf(2, 3)
    if (kind(values) != 1 || kind(arrayOf(1)) != 2 || kind(null) != 0) return "kind"
    return if (values[1] == 3 && bounds(zeros) == 7) "OK" else "FAIL"
}
