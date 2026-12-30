import kotlin.coroutines.*
private lateinit var saved: Continuation<Char>
private suspend fun read(): Char = suspendCoroutine { saved = it }
fun box(): String {
    var result = ""
    val call: suspend () -> Char = { read() }
    call.startCoroutine(Continuation(EmptyCoroutineContext) {
        val value: Any = it.getOrThrow()
        result = if (value is Char && value == 'K') "OK" else "wrong type"
    })
    saved.resume('K')
    return result
}
