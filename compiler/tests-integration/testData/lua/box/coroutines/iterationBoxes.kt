import kotlin.coroutines.*

private lateinit var pending: Continuation<Unit>
private suspend fun waitHere(): Unit = suspendCoroutine { pending = it }
fun box(): String {
    var result = ""
    val job: suspend () -> String = {
        var first: () -> Int = { 0 }
        var last: () -> Int = { 0 }
        for (i in 1..2) {
            var n = i
            val next = { ++n }
            waitHere()
            n += 10
            if (i == 1) first = next else last = next
        }
        if (first() == 12 && last() == 13 && first() == 13) "OK" else "shared iteration"
    }
    job.startCoroutine(Continuation(EmptyCoroutineContext) { result = it.getOrThrow() })
    pending.resume(Unit)
    pending.resume(Unit)
    return result
}
