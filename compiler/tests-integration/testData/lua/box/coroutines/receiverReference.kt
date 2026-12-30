import kotlin.coroutines.*
import kotlin.coroutines.intrinsics.*

private suspend fun String.concat(): String = this + "K"
fun box(): String {
    var trace = ""
    val done = Continuation<String>(EmptyCoroutineContext) { trace += it.getOrThrow() }
    val ref: suspend String.() -> String = String::concat
    val result = ref.startCoroutineUninterceptedOrReturn("O", done)
    if (trace != "" || result != "OK") return "immediate"
    ref.startCoroutine("O", done)
    return trace
}
