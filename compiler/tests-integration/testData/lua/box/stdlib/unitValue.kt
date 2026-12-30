private var calls = 0
private fun action() { calls++ }

private fun <T> erased(block: () -> T): Any? = block()
private fun <T> identity(value: T): T = value

fun box(): String {
    val captured: Result<Unit> = runCatching { action() }
    if (captured.getOrNull() !== Unit) return "result"
    if (identity(action()) !== Unit) return "generic"
    if (erased(::action) !== Unit || erased { action() } !== Unit) return "callable"
    if (calls != 4) return "effects"
    val value: Any = Unit
    if (value !is Unit || value.toString() != "kotlin.Unit") return "erased"
    if ((42 as Any) is Unit) return "other"
    return "OK"
}
