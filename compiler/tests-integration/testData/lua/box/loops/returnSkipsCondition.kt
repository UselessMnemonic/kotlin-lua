fun value(): Int {
    var n = 0
    do {
        return n
    } while (n++ < 1)
}

fun box() = if (value() == 0) "OK" else "FAIL"
