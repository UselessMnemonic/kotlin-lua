class Trace {
    var log = 0

    fun mark(n: Int): Int {
        log = log * 10 + n
        return n
    }

    fun sum(a: Int, b: Int = mark(a + 1), c: Int, d: Int = mark(b + 1)): Int = a + b + c + d
}

fun nullable(n: Int? = 4): Int = if (n == null) 0 else n

fun snapshot(n: Int, effect: Int = 0): Int = n + effect

fun box(): String {
    val trace = Trace()
    if (trace.sum(c = trace.mark(4), a = trace.mark(1)) != 10 || trace.log != 4123) return "order"
    if (nullable(null) != 0 || nullable() != 4) return "null"
    var n = 1
    val result = snapshot(n, runEffect { n = 9 })
    return if (result == 1 && n == 9) "OK" else "snapshot"
}

fun runEffect(block: () -> Unit): Int {
    block()
    return 0
}
