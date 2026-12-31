import kotlin.coroutines.*

private lateinit var pending: Continuation<String>

private open class Task : suspend () -> String {
    override suspend fun invoke(): String = "now"
}

private class Delayed : Task() {
    override suspend fun invoke(): String = suspendCoroutine { pending = it }
}

private class Operator {
    operator fun invoke() = "not a function"
}

private fun callable(value: Any): Boolean =
    value is Function2<*, *, *> && value is SuspendFunction0<*> && value is SuspendFunction1<*, *>

fun box(): String {
    val task: Task = Delayed()
    check(callable(task) && callable(::box) && callable({}) && !callable(Operator()))
    var trace = ""
    val failure = IllegalStateException()
    val completion = Continuation<String>(EmptyCoroutineContext) {
        trace += if (it.exceptionOrNull() === failure) "!" else it.getOrThrow()
    }
    Task().startCoroutine(completion)
    task.startCoroutine(completion)
    check(trace == "now")
    pending.resume("later")
    check(trace == "nowlater")
    task.startCoroutine(completion)
    pending.resumeWithException(failure)
    check(trace == "nowlater!")
    return "OK"
}
