fun box(): String {
    var i = 0
    var sum = 0
    while (i++ < 3) {
        if (i == 2) continue
        sum += i
    }
    i--
    var n = 2147483647
    val before = n++
    return if (sum == 4 && --i == 2 && n == -2147483648 && before == 2147483647) "OK" else "FAIL"
}
