private class Cause : Exception() {
    override fun toString(): String = "cause"
}

fun box(): String {
    val empty = IllegalArgumentException()
    if (empty.message != null || empty.cause != null) return "empty"

    val detail = IllegalStateException("detail")
    if (detail.message != "detail" || detail.cause != null) return "message"

    val cause = Cause()
    val wrapped = IllegalArgumentException(cause)
    if (wrapped.cause !== cause || wrapped.message != "cause") return "cause"
    val both = IllegalStateException(null, cause)
    if (both.cause !== cause || both.message != null) return "null message"
    val missing: Throwable? = null
    val absent = RuntimeException(missing)
    if (absent.cause != null || absent.message != null) return "null cause"

    if (NoSuchElementException().message != null) return "empty element"
    if (IndexOutOfBoundsException("index").message != "index") return "index"
    if (NumberFormatException("number").message != "number") return "number"
    return "OK"
}
