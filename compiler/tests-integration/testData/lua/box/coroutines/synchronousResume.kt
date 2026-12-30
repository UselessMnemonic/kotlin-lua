import kotlin.coroutines.*

private lateinit var saved: Continuation<String>
private var trace = ""

private suspend fun read(): String = suspendCoroutine {
    saved = it
    it.resume("K")
    trace += "O"
}

fun box(): String {
    val block: suspend () -> String = { read() }
    block.startCoroutine(Continuation(EmptyCoroutineContext) { trace += it.getOrThrow() })
    try {
        saved.resume("again")
        return "accepted second resume"
    } catch (e: IllegalStateException) {
        return trace
    }
}
