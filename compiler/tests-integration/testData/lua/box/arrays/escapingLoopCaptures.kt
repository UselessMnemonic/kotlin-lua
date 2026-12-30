private class Counters(val increment: () -> Int, val read: () -> Int)

private fun counters(): Array<Counters?> {
    val result = arrayOfNulls<Counters>(2)
    var shared = 0
    for (i in result.indices) {
        var local = i
        try {
            fun increment(): Int {
                shared++
                return ++local
            }
            result[i] = Counters(::increment) { shared * 10 + local }
            if (i == 0) continue
            break
        } finally {
            local += 2
            shared++
        }
    }
    return result
}

fun box(): String {
    val counters = counters()
    val first = counters[0]!!
    val second = counters[1]!!
    if (first.read() != 22 || second.read() != 23) return "finally"
    if (first.increment() != 3 || second.read() != 33) return "first"
    if (second.increment() != 4 || first.read() != 43) return "second"
    return "OK"
}
