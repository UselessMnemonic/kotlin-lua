fun box(): String {
    var expected = 9
    for (i in (1..10 step 2).reversed()) {
        if (i != expected) return "reverse"
        expected -= 2
    }
    if (expected != -1) return "count"
    var sum = 0
    for (i in (10 downTo 1 step 4).reversed()) sum += i
    if (sum != 18) return "descending"
    for (i in (1 until 11 step 4) step 3) sum -= i
    if (sum != 6) return "restep"
    for (i in (1..<6).reversed() step 2) sum += i
    return if (sum == 15) "OK" else "exclusive"
}
