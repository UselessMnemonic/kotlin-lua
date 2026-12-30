import kotlin.coroutines.*

private suspend fun nullable(): String? = null
private suspend fun done() {}

fun box(): String {
    var trace = ""
    val nullableBlock: suspend () -> String? = { nullable() }
    nullableBlock.startCoroutine(Continuation(EmptyCoroutineContext) {
        trace += if (it.getOrThrow() == null) "O" else "unexpected value"
    })

    val unitBlock: suspend () -> Unit = { done() }
    unitBlock.startCoroutine(Continuation(EmptyCoroutineContext) {
        val value: Any? = it.getOrThrow()
        trace += if (value === Unit) "K" else "missing Unit"
    })
    return trace
}
