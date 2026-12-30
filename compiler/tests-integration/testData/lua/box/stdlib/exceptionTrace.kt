private class Problem(message: String, cause: Throwable?) : Exception(message, cause)

fun box(): String {
    val inner = Exception("inner")
    val outer = Problem("outer", inner)
    val suppressed = Exception("cleanup")
    outer.addSuppressed(suppressed)
    suppressed.addSuppressed(outer)
    val text = outer.stackTraceToString()
    check(text.startsWith("Problem: outer"))
    check("Suppressed: Exception: cleanup" in text)
    check("CIRCULAR REFERENCE" in text)
    check("Caused by: Exception: inner" in text)
    check(inner.toString() == "Exception: inner")
    return "OK"
}
