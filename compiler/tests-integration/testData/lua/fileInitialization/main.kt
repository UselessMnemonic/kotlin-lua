var trace = ""

fun record(value: String): String {
    trace += value
    return value
}

fun main() {
    val read = ::second
    if (trace != "" || constant != 42 || read.name != "second") return println("early")
    if (version() != 1 || trace != "AB" || read() != "AB") return println("order")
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
