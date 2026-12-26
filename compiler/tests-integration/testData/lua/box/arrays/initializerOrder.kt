class Trace {
    var events = 0
    fun size(n: Int): Int {
        events++
        return n
    }
    fun initializer(): (Int) -> Int {
        if (events == 1) events++
        return { index ->
            events++
            index
        }
    }
}

fun invalid(trace: Trace): Int = try {
    Array(trace.size(-1), trace.initializer()).size
} catch (e: IllegalArgumentException) {
    trace.events
}

fun box(): String {
    val trace = Trace()
    val array = Array(trace.size(3), trace.initializer())
    if (trace.events != 5 || array[0] != 0 || array[2] != 2) return "order"
    if (invalid(Trace()) != 2) return "negative"
    val functions = Array(3) { i -> { i } }
    if (functions[0]() != 0 || functions[2]() != 2) return "capture"
    var calls = 0
    @Suppress("RETURN_VALUE_NOT_USED") // Discarding the array must still run its initializer.
    Array(2) { calls++ }
    return if (calls == 2) "OK" else "FAIL"
}
