fun box(): String {
    var sum = 0
    for (i in 1..3) sum += i
    for (i in 3 downTo 1) sum -= i
    for (i in -2..<2) sum += i
    for (i in -2 until 2) sum -= i
    for (i in 3..1) return "ascending"
    for (i in 1 downTo 3) return "descending"
    for (i in 2..<2) return "exclusive"
    return if (sum == 0) "OK" else "sum"
}
