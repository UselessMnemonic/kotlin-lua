fun box(): String {
    var sum = 0
    outer@ for (i in 1..5) {
        val a = Array(2) { j ->
            if (i == 2) continue@outer
            if (i == 4) break@outer
            i + j
        }
        sum += a[1]
    }
    return if (sum == 6) "OK" else "FAIL"
}
