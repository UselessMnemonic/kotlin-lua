fun find(limit: Int): Int {
    val values = Array(4) { i ->
        if (i == limit) return i
        if (i == 1) return@Array 10
        i
    }
    return values[1]
}

fun box(): String {
    if (find(2) != 2 || find(5) != 10) return "return"
    val nested = Array(2) { i -> Array(3) { j -> { i + j } } }
    return if (nested[0][1]() == 1 && nested[1][2]() == 3) "OK" else "FAIL"
}
