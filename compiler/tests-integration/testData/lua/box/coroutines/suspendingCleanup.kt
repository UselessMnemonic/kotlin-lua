import kotlin.coroutines.*

private lateinit var saved: Continuation<String>
private var trace = ""
private suspend fun pause(): String = suspendCoroutine { saved = it }
private suspend fun operation(): String {
    try {
        return pause()
    } catch (failure: IllegalArgumentException) {
        trace += "C"
        return pause()
    } finally {
        trace += "F"
        trace += pause()
    }
}
fun box(): String {
    val block: suspend () -> String = { operation() }
    block.startCoroutine(Continuation(EmptyCoroutineContext) { trace += it.getOrThrow() })
    if (trace != "") return "start"
    saved.resumeWithException(IllegalArgumentException())
    if (trace != "C") return "catch: $trace"
    saved.resume("K")
    if (trace != "CF") return "finally: $trace"
    saved.resume("O")
    return if (trace == "CFOK") "OK" else trace
}
