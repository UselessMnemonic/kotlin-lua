fun box(): String {
    var n = 0
    do {
        break
    } while (n++ < 1)
    return if (n == 0) "OK" else "FAIL"
}
