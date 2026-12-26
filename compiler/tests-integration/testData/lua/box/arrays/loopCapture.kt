fun box(): String {
    var first: () -> Int = { -1 }
    var last: () -> Int = { -1 }
    val array = arrayOf(5, 8, 13)
    for ((index, value) in array.withIndex()) {
        val get = { index + value }
        if (index == 0) first = get
        last = get
    }
    array[0] = 42
    if (first() != 5 || last() != 15) return "array"
    for (i in 1..3) {
        if (i == 1) first = { i }
        last = { i }
    }
    return if (first() == 1 && last() == 3) "OK" else "range"
}
