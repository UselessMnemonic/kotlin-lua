var trace = ""

fun record(value: String): String {
    trace += value
    return value
}

fun main() {
    if (trace != "" || constant != 42) return println("early")
    if (version() != 1 || trace != "AB" || second != "AB") return println("order")
    version()
    writable = "changed"
    if (trace != "ABC" || writable != "changed") return println("write")
    if (invokeNow { trace } != "ABCD") return println("inline")
    var failure: RuntimeException? = null
    try {
        fail()
    } catch (e: RuntimeException) {
        failure = e
    }
    try {
        fail()
    } catch (e: RuntimeException) {
        if (failure === e && trace == "ABCDF") return println("OK")
    }
    println("failure")
}
