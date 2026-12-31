private object Counter {
    var attempts = 0
    val cause = IllegalStateException()
}

private object Broken {
    init {
        Counter.attempts++
        throw Counter.cause
    }
}

private object NilFailure {
    init { fail(null) }
}

private object FalseFailure {
    init { fail(false) }
}

private object TableFailure {
    init { fail(math) }
}

private external val math: kotlin.lua.LuaTable

private fun fail(value: dynamic): Nothing {
    Counter.attempts++
    throw value
}

private fun checkFailure(name: String, cause: Any?, access: () -> Any) {
    try {
        error("Expected failure for $name, got ${access()}")
    } catch (e: Error) {
        check(e::class.simpleName == "ExceptionInInitializerError")
        check(e.cause === cause)
    }
    try {
        error("Unexpected retry for $name returned ${access()}")
    } catch (e: Error) {
        check(e::class.simpleName == "NoClassDefFoundError")
        check(e.message == "Could not initialize class $name")
    }
}

private class Ordinary(fail: Boolean) {
    init { if (fail) throw Counter.cause }
}

fun box(): String {
    checkFailure("Broken", Counter.cause) { Broken }
    checkFailure("NilFailure", null) { NilFailure }
    checkFailure("FalseFailure", false) { FalseFailure }
    checkFailure("TableFailure", math) { TableFailure }
    check(Counter.attempts == 4)
    try {
        Ordinary(true)
        return "constructor did not throw"
    } catch (e: IllegalStateException) {
        check(e === Counter.cause)
    }
    Ordinary(false)
    return "OK"
}
