import kotlin.coroutines.*

private lateinit var pending: Continuation<Unit>
private var trace = ""
private suspend fun read(failure: dynamic): String {
    try {
        suspendCoroutine<Unit> { pending = it }
        throw failure
    } catch (e: dynamic) {
        if (e !== failure) return "changed"
        trace += "O"
    } finally {
        suspendCoroutine<Unit> { pending = it }
        trace += "K"
    }
    return trace
}
fun box(): String {
    var result = ""
    val b: suspend () -> String = { read(null) }
    b.startCoroutine(Continuation(EmptyCoroutineContext) { result = it.getOrThrow() })
    pending.resume(Unit)
    if (result != "" || trace != "O") return "cleanup"
    pending.resume(Unit)
    return result
}
