class Problem(message: String, cause: Throwable) : RuntimeException(message, cause)

fun recover(value: Throwable): Throwable = try {
    throw value
} catch (e: Error) {
    Error()
} catch (e: RuntimeException) {
    e
} catch (e: Throwable) {
    Throwable()
}

fun native(value: dynamic): Int = try {
    throw value
} catch (e: Throwable) {
    1
} catch (e: dynamic) {
    2
}

fun box(): String {
    val cause = Exception("cause")
    val problem = Problem("detail", cause)
    val caught = recover(problem)
    val ok = unmatched(problem) === problem && caught === problem && caught.cause === cause && caught.message != null &&
            native(problem) == 1 && native(false) == 2 && native(null) == 2 && native("Error") == 2
    return if (ok) "OK" else "FAIL"
}

fun unmatched(value: Throwable): Throwable = try {
    try {
        throw value
    } catch (e: Error) {
        e
    }
} catch (e: Exception) {
    e
}
