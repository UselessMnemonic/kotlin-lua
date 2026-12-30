import kotlin.coroutines.*

private lateinit var pending: Continuation<String>
private var trace = ""

private suspend fun read(): String {
    try {
        return suspendCoroutine { pending = it }
    } finally {
        trace += "O"
    }
}

fun box(): String {
    val failure = IllegalStateException("failed")
    val block: suspend () -> String = { read() }
    block.startCoroutine(Continuation(EmptyCoroutineContext) {
        trace += if (it.exceptionOrNull() === failure) "K" else "wrong result"
    })
    if (trace != "") return "premature cleanup or completion"
    pending.resumeWithException(failure)
    return trace
}
