import kotlin.coroutines.*

private var pending: Continuation<Unit>? = null
private var closed = false
private var done = false

private suspend fun exercise(): String = AutoCloseable { closed = true }.use {
    suspendCoroutine<Unit> { pending = it }
    check(!closed)
    "OK"
}

fun box(): String {
    ::exercise.startCoroutine(Continuation(EmptyCoroutineContext) {
        done = closed && it.getOrThrow() == "OK"
    })
    check(!closed && !done)
    pending!!.resume(Unit)
    check(done)
    return "OK"
}
