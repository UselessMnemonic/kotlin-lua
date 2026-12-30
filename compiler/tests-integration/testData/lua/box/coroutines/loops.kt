import kotlin.coroutines.*

private lateinit var pending: Continuation<String>
private var calls = 0

private suspend fun collect(): String {
    var first: () -> String = { "missing first" }
    var last: () -> String = { "missing last" }
    for (i in 1..4) {
        if (i == 2) continue
        val text = suspendCoroutine<String> {
            calls++
            pending = it
        }
        val read = { "$i$text" }
        if (i == 1) first = read else {
            last = read
            break
        }
    }
    return first() + last()
}

fun box(): String {
    var result = ""
    val block: suspend () -> String = { collect() }
    block.startCoroutine(Continuation(EmptyCoroutineContext) { result = it.getOrThrow() })
    if (calls != 1 || result != "") return "first suspension"
    pending.resume("O")
    if (calls != 2 || result != "") return "continue"
    pending.resume("K")
    if (calls != 2 || result != "1O3K") return "captures: $calls, $result"
    return "OK"
}
