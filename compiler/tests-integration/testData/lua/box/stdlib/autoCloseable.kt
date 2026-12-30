private fun preservesNativeFailure(payload: dynamic): Boolean {
    var closed = false
    try {
        AutoCloseable { closed = true }.use { throw payload }
    } catch (failure: Throwable) {
        return false
    } catch (failure: dynamic) {
        return closed && failure === payload
    }
}

fun box(): String {
    val primary = Exception("body")
    val inner = Exception("inner")
    val outer = Exception("outer")
    try {
        AutoCloseable { throw outer }.use {
            AutoCloseable { throw inner }.use {
                throw primary
            }
        }
    } catch (failure: Throwable) {
        check(failure === primary)
        failure.addSuppressed(failure)
        val suppressed = failure.suppressedExceptions
        check(suppressed.size == 2 && suppressed[0] === inner && suppressed[1] === outer)
    }
    check(preservesNativeFailure(null) && preservesNativeFailure(false))
    return "OK"
}
