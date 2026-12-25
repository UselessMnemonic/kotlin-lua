fun box(): String {
    val values = arrayOf<Int?>(1, null, 3, null)
    var count = 0
    var sum = 0
    for ((i, v) in values.withIndex()) {
        if (i != count) return "index"
        count++
        if (v != null) sum += v
    }
    for ((i, _) in values.withIndex()) sum += i
    for ((_, v) in values.withIndex()) if (v == null) sum++
    return if (count == 4 && sum == 12) "OK" else "FAIL"
}
