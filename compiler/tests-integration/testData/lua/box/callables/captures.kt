class Counters(val inc: () -> Unit, val read: () -> Int)
fun counters(initial: Int): Counters {
    var n = initial
    val increment: () -> Unit = { n += 1 }
    return Counters(increment) { n }
}

class Offset(val n: Int) {
    fun offset(delta: Int): (Int) -> Int = { value -> n + delta + value }
}

fun nested(x: Int): (Int) -> (Int) -> Int = { y -> { z -> x + y + z } }

fun box(): String {
    var base = 1
    val protected = try {
        { base + 1 }
    } catch (t: dynamic) {
        { 0 }
    }
    base = 4
    if (protected() != 5) return "protected"
    val first = counters(3)
    val second = counters(7)
    first.inc()
    first.inc()
    val f = Offset(10).offset(2)
    return if (first.read() == 5 && second.read() == 7 &&
        f(1) == 13 && nested(1)(2)(3) == 6) "OK" else "FAIL"
}
