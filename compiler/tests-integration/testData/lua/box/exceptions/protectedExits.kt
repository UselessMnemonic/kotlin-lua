class Trace {
    var total = 0

    fun run(): Int {
        outer@ for (i in 1..5) {
            try {
                for (j in 1..2) {
                    try {
                        if (i == 2) continue@outer
                        if (i == 4) break@outer
                        total += j
                    } finally {
                        total += 10
                    }
                }
            } finally {
                total += 100
            }
        }
        return total
    }

    fun early(n: Int): Int {
        try {
            if (n == 1) return total
            if (n == 2) throw IllegalStateException()
        } catch (e: IllegalStateException) {
            return 2
        } finally {
            total += 1
            if (n == 3) return 3
        }
        return 4
    }
}

fun box(): String {
    val trace = Trace()
    if (trace.run() != 466) return "loop"
    if (trace.early(1) != 466 || trace.early(2) != 2) return "return"
    if (trace.early(3) != 3 || trace.early(4) != 4) return "finally"
    return if (trace.total == 470) "OK" else "cleanup"
}
