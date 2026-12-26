fun box(): String {
    var f: (Int) -> Int = { it + 1 }
    val replace = {
        f = { it + 10 }
        5
    }
    val first = f(replace())
    return if (first == 6 && f(5) == 15) "OK" else "FAIL"
}
