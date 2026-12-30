import kotlin.coroutines.*
import kotlin.coroutines.intrinsics.*

private object Dispatch : AbstractCoroutineContextElement(ContinuationInterceptor), ContinuationInterceptor {
    var intercepts = 0
    var releases = 0
    override fun <T> interceptContinuation(continuation: Continuation<T>): Continuation<T> {
        intercepts++
        return Continuation(continuation.context) { continuation.resumeWith(it) }
    }
    override fun releaseInterceptedContinuation(continuation: Continuation<*>) { releases++ }
}

fun box(): String {
    var answer = "FAIL"
    var completions = 0
    var pending: Continuation<String>? = null
    val block: suspend () -> String = {
        check(coroutineContext[ContinuationInterceptor] === Dispatch)
        val s = suspendCoroutineUninterceptedOrReturn<String> {
            check(it.context[ContinuationInterceptor] === Dispatch)
            pending = it.intercepted()
            check(pending === it.intercepted())
            COROUTINE_SUSPENDED
        }
        s + "K"
    }
    val start = block.createCoroutineUnintercepted(Continuation(Dispatch) {
        completions++
        answer = it.getOrThrow()
    })
    val wrapped = start.intercepted()
    check(wrapped === start.intercepted())
    wrapped.resume(Unit)
    check(completions == 0)
    check(Dispatch.releases == 0)
    pending!!.resume("O")
    check(completions == 1)
    check(Dispatch.intercepts > 0)
    check(Dispatch.intercepts == Dispatch.releases)
    return answer
}
