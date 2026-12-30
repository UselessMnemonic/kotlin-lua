import kotlin.coroutines.*

fun box(): String {
    val block = suspend { "OK" }
    var value = "not called"
    block.startCoroutine(Continuation(EmptyCoroutineContext) { value = it.getOrThrow() })
    return value
}
