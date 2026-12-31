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
    try {
        fail()
        return println("missing failure")
    } catch (e: Error) {
        check(e::class.simpleName == "ExceptionInInitializerError")
        check(e.cause is RuntimeException && e.cause?.message == "failure")
    }
    try {
        fail()
    } catch (e: Error) {
        check(e::class.simpleName == "NoClassDefFoundError")
        check(e.message == "Could not initialize file")
        if (trace == "ABCDF") return println("OK")
    }
    println("failure")
}
