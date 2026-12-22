fun box(): String {
    var i = 0
    while (if (i < 4) {
        i += 1
        true
    } else false) {
        if (i > 4) return "FAIL"
    }
    do {
        if (i == 0) return "FAIL"
        i -= 1
        if (i == 2) continue
    } while (if (i == 2) false else i > 0)
    return if (i == 2) "OK" else "FAIL"
}
