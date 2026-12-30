import kotlin.coroutines.*

private lateinit var pending: Continuation<Unit>

private suspend fun fetch(value: dynamic): dynamic =
    try {
        value
    } finally {
        suspendCoroutine<Unit> { pending = it }
    }

private fun verify(value: dynamic) {
    var completed = false
    val block: suspend () -> dynamic = { fetch(value) }
    block.startCoroutine(Continuation(EmptyCoroutineContext) {
        check(it.getOrThrow() === value)
        completed = true
    })
    check(!completed)
    pending.resume(Unit)
    check(completed)
}

fun box(): String {
    verify(null)
    verify(false)
    verify(42)
    return "OK"
}
