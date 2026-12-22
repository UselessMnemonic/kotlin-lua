fun sum(limit: Int): Int {
    var i = 0
    var total = 0
    while (i < limit) {
        i += 1
        if (i == 2) continue
        if (i == 5) break
        total += i
    }
    return total
}

fun box() = if (sum(0) == 0 && sum(10) == 8) "OK" else "FAIL"
