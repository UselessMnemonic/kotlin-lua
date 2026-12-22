fun box(): String {
    var i = 0
    var total = 0
    outer@ while (i < 5) {
        i += 1
        var j = 0
        do {
            j += 1
            if (i == 2) continue@outer
            if (i == 4) break@outer
            total += j
        } while (j < 2)
        total += 10
    }
    return if (total == 26 && i == 4) "OK" else "FAIL"
}
