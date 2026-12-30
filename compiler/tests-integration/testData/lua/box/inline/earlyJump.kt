private inline fun evaluate(block: () -> Int): Int = block()

// An unconditional jump can precede the inlined block's syntactic result.
private fun earlyReturn(): Int = evaluate {
    val n = 41
    return n + 1
    0
}

private fun loop(): Int {
    var visited = 0
    outer@ for (i in 1..4) {
        visited += i
        if (i == 1) {
            visited += evaluate {
                continue@outer
                100
            }
        }
        visited += evaluate {
            break@outer
            200
        }
    }
    return visited
}

fun box(): String {
    if (earlyReturn() != 42) return "return"
    return if (loop() == 3) "OK" else "loop"
}
