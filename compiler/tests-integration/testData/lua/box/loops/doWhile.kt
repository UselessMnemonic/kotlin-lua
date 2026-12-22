fun count(limit: Int): Int {
    var n = 0
    do {
        n += 1
        val more = n < limit
        if (n == 2) continue
        if (n == 4) break
    } while (more)
    return n
}

fun box() = if (count(0) == 1 && count(2) == 2 && count(8) == 4) "OK" else "FAIL"
