import kotlin.coroutines.*

private lateinit var pending: Continuation<String>
private var calls = 0

private suspend fun read(): String = suspendCoroutine {
    calls++
    pending = it
}

private class Reader(val suffix: String) {
    suspend fun readBoth(): String {
        val first = read()
        val second = read()
        return first + second + suffix
    }
}

fun box(): String {
    var result = ""
    val block: suspend () -> String = { Reader("!").readBoth() }
    block.startCoroutine(Continuation(EmptyCoroutineContext) { result += it.getOrThrow() })
    if (calls != 1 || result != "") return "first suspension"
    pending.resume("O")
    if (calls != 2 || result != "") return "second suspension"
    pending.resume("K")
    if (calls != 2 || result != "OK!") return "completion: $calls, $result"
    return "OK"
}
