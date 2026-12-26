class Source {
    var calls = 0
    val values = arrayOf<Int?>(1, null, 3, null)

    fun load(): Array<Int?> {
        calls++
        return values
    }
}

fun box(): String {
    val source = Source()
    var count = 0
    var sum = 0
    for (value in source.load()) {
        count++
        source.values[2] = 7
        if (value == null) continue
        sum += value
    }
    if (count != 4 || sum != 8 || source.calls != 1) return "iteration"
    for (i in source.load().indices.reversed() step 2) sum += i
    if (sum != 12 || source.calls != 2) return "indices"
    for (x in arrayOf<Int>()) return "empty"
    for (i in arrayOf<Int>().indices) return "empty indices"
    return "OK"
}
