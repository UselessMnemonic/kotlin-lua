private var trace = ""

private class Printable {
    override fun toString(): String {
        trace += "T"
        return "ignored"
    }
}

private fun read(value: Any?): Any? {
    trace += "R"
    return value
}

fun box(): String {
    read(Printable()).toString()
    read(null).toString()
    (read("text") as CharSequence).toString()
    return if (trace == "RTRR") "OK" else trace
}
