import kotlin.coroutines.*

private class Tag(val name: String) : AbstractCoroutineContextElement(Key) {
    companion object Key : CoroutineContext.Key<Tag>
}

private object Interceptor : AbstractCoroutineContextElement(ContinuationInterceptor), ContinuationInterceptor {
    override fun <T> interceptContinuation(continuation: Continuation<T>) = continuation
}

fun box(): String {
    val context = EmptyCoroutineContext + Tag("bad") + Interceptor + Tag("OK")
    check(context[Tag]?.name == "OK")
    check(context[ContinuationInterceptor] === Interceptor)
    var answer = "bad"
    val continuation = Continuation<String>(context) { answer = it.getOrThrow() }
    continuation.resume("OK")
    return answer
}
