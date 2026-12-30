fun box(): String {
    val empty = AssertionError()
    if (empty.message != null || empty.cause != null) return "empty"
    val text = AssertionError("text")
    if (text.message != "text" || text.cause != null) return "text"
    val number = AssertionError(42)
    if (number.message != "42" || number.cause != null) return "number"
    val value: Any? = null
    val absent = AssertionError(value)
    if (absent.message != null || absent.cause != null) return "null"
    val cause = IllegalStateException("cause")
    val wrapped = AssertionError(cause)
    if (wrapped.message != cause.toString() || wrapped.cause !== cause) return "wrapped"
    val explicit = AssertionError("explicit", cause)
    try {
        throw explicit
    } catch (e: Exception) {
        return "exception"
    } catch (e: AssertionError) {
        if (e !== explicit || e.message != "explicit" || e.cause !== cause) return "explicit"
    }
    try {
        throw wrapped
    } catch (e: Error) {
        if (e !== wrapped) return "error"
    }
    return "OK"
}
