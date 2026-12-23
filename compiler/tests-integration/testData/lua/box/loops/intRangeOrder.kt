fun box(): String {
    var n = 1
    var sum = 0
    for (i in n++..++n) {
        sum += i
        n++
    }
    if (sum != 6 || n != 6) return "bounds"
    outer@ for (i in 1..4) {
        for (j in 3 downTo 1) {
            if (i == 3) break@outer
            if (j == 2) continue@outer
            sum += j
        }
    }
    return if (sum == 12) "OK" else "jumps"
}
