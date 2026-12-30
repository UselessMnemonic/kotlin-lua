import kotlin.coroutines.*

private lateinit var pending: Continuation<Unit>

private fun checkCompletion(payload: dynamic, delayed: Boolean) {
    val block: suspend () -> String? = {
        if (delayed) suspendCoroutine<Unit> { pending = it }
        throw payload
    }
    var completed = false
    block.startCoroutine(Continuation(EmptyCoroutineContext) { result ->
        check(!completed)
        if (payload === null) {
            check(result.isSuccess && result.getOrThrow() == null)
            completed = true
            return@Continuation
        }
        check(result.isFailure && result.exceptionOrNull() === payload)
        try {
            result.getOrThrow()
            error("Expected failure")
        } catch (failure: dynamic) {
            check(failure === payload)
        }
        completed = true
    })
    if (delayed) {
        check(!completed)
        pending.resume(Unit)
    }
    check(completed)
}

fun box(): String {
    checkCompletion(null, false)
    checkCompletion(null, true)
    checkCompletion(false, false)
    checkCompletion(false, true)
    checkCompletion("failure", false)
    checkCompletion("failure", true)
    return "OK"
}
