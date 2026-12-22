fun first(limit: Int): Int {
    var i = 0
    while (i < limit) {
        if (i == 3) return i
        i += 1
    }
    return -1
}

fun box() = if (first(4) == 3 && first(0) == -1) "OK" else "FAIL"
