fun check(x: Int): Int {
    var count = 0
    val value = if (x == 1) 1 else if (if (x > 0) {
        count += 1
        true
    } else false) 2 else 3
    return count + value
}

fun box() = if (check(1) == 1 && check(2) == 3 && check(0) == 3) "OK" else "FAIL"
