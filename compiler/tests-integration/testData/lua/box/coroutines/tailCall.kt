import kotlin.coroutines.*

private lateinit var pending: Continuation<String>

private suspend fun awaitValue(): String = suspendCoroutine { pending = it }
private suspend fun forward(): String = awaitValue()

fun box(): String {
    var result = ""
    val block: suspend () -> String = { forward() }
    block.startCoroutine(Continuation(EmptyCoroutineContext) { result += it.getOrThrow() })
    if (result != "") return "completed early"
    pending.resume("OK")
    return result
}
