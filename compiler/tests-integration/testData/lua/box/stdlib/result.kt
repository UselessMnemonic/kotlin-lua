private fun capture(value: Int?, failure: Throwable?): Result<Int?> = runCatching {
    if (failure != null) throw failure
    value
}

// runCatching catches Throwable. Raw Lua failures remain available to a dynamic handler.
private fun preservesNativeFailure(payload: dynamic): Boolean = try {
    runCatching<Unit> { throw payload }
    false
} catch (caught: dynamic) {
    caught === payload
}

fun box(): String {
    if (!preservesNativeFailure(null) || !preservesNativeFailure(false)) return "native failure"
    val empty = capture(null, null)
    if (!empty.isSuccess || empty.isFailure || empty.getOrThrow() != null) return "successful null"
    if (empty.getOrElse { 1 } != null || Result.success(false).getOrThrow()) return "fallback"

    val cause = IllegalArgumentException("test")
    val failed = capture(42, cause)
    if (failed.isSuccess || !failed.isFailure || failed.exceptionOrNull() !== cause) return "identity"
    if (failed.getOrNull() != null || failed.getOrElse { 7 } != 7) return "failure"
    try {
        return "unexpected ${failed.getOrThrow()}"
    } catch (caught: Throwable) {
        if (caught !== cause) return "rethrow"
    }

    val mapped = Result.success(21).map { it * 2 }
    if (mapped.getOrThrow() != 42 || Result.failure<Int>(cause).recover { 42 }.getOrThrow() != 42) return "transform"
    return "OK"
}
