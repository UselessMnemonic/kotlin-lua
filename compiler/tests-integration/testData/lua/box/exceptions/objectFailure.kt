object Counter {
    var attempts = 0
}

object Broken {
    init {
        Counter.attempts += 1
        throw IllegalStateException()
    }
}

fun attempt(): Boolean = try {
    Broken !== Broken
} catch (e: IllegalStateException) {
    true
}

fun box(): String = if (attempt() && attempt() && Counter.attempts == 1) "OK" else "FAIL"
