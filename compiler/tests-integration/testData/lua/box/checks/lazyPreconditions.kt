fun box(): String {
    var calls = 0
    require(true) { calls++; "no" }
    check(true) { calls++; "no" }
    if (calls != 0) return "eager"
    try {
        require(false) { calls++; "detail" }
        return "require"
    } catch (e: IllegalArgumentException) {
        if (e.message != "detail" || calls != 1) return "message"
    }
    try {
        error("failure")
    } catch (e: IllegalStateException) {
        if (e.message != "failure") return "error"
    }
    val value: Boolean? = false
    if (checkNotNull(value) || requireNotNull(value)) return "false"
    return "OK"
}
