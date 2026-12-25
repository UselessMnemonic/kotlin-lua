class Trace {
    var count = 0
    fun stride(n: Int): Int {
        count++
        return n
    }
}

fun empty(trace: Trace, stride: Int): Int = try {
    for (i in (3..1 step trace.stride(stride)) step trace.stride(2)) trace.count++
    0
} catch (e: IllegalArgumentException) {
    trace.count
}

fun sum(trace: Trace, stride: Int): Int {
    var result = 0
    for (i in (10 downTo 1 step trace.stride(stride)).reversed()) result += i
    return result
}

fun box(): String {
    val trace = Trace()
    val ok = empty(Trace(), 0) == 1 && empty(Trace(), -1) == 1 &&
            sum(trace, 2) == 30 && trace.count == 1
    return if (ok) "OK" else "FAIL"
}
