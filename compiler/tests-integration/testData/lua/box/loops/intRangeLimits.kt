fun box(): String {
    val min = -2147483647 - 1
    val max = 2147483647
    var count = 0
    for (i in min until min) return "underflow"
    for (i in min..<min) return "underflow"
    for (i in max - 1..max) {
        if (i < 0) return "wrapped"
        count++
    }
    for (i in min + 1 downTo min) {
        if (i > 0) return "wrapped"
        count++
    }
    return if (count == 4) "OK" else "count"
}
