object Trace {
    var order = 0
}

enum class Signal(val code: Int = 3) {
    STOP(1), WAIT(2), GO;

    init {
        Trace.order = Trace.order * 10 + code
    }

    companion object {
        val initialized = Trace.order
        val first = STOP
    }

    fun next() = if (this == STOP) WAIT else GO
}

fun box(): String {
    if (Trace.order != 0) return "early"
    if (Signal.initialized != 123 || Signal.first !== Signal.STOP) return "companion"
    val go: Any = Signal.GO
    if (Trace.order != 123 || go !== Signal.GO || go == Signal.WAIT) return "identity"
    if (Signal.WAIT.ordinal != 1 || Signal.STOP.name != "STOP" || go.toString() != "GO") return "metadata"
    if (Signal.STOP.next() !== Signal.WAIT || Signal.GO.code != 3 || Trace.order != 123) return "body"
    return "OK"
}
