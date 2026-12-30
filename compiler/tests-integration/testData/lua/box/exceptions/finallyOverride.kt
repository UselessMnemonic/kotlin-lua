private class Trace {
    var count = 0

    fun run(mode: Int): Int {
        return try {
            try {
                if (mode == 0) return 10
                throw IllegalArgumentException()
            } catch (e: IllegalArgumentException) {
                if (mode == 1) return 11
                throw IllegalStateException()
            } finally {
                count += 1
                if (mode == 1 || mode == 2) return 12
                if (mode == 0) throw IllegalStateException()
            }
        } catch (e: IllegalStateException) {
            13
        } finally {
            count += 10
        }
    }

    fun loop(): Int {
        outer@ for (i in 1..3) {
            try {
                try {
                    if (i == 1) return -1
                    throw IllegalStateException()
                } finally {
                    if (i == 1) continue@outer
                    break@outer
                }
            } finally {
                count += 1
            }
        }
        return count
    }
}

fun box(): String {
    val trace = Trace()
    if (trace.run(0) != 13) return "throw over return"
    if (trace.run(1) != 12) return "return over return"
    if (trace.run(2) != 12) return "return over throw"
    if (trace.run(3) != 13) return "propagate throw"
    if (trace.count != 44) return "cleanup count"
    if (Trace().loop() != 2) return "continue and break"
    return "OK"
}
