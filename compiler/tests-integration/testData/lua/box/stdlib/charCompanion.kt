private fun Char.Companion.identifier(): Char.Companion = this
private fun sameValue(a: Any, b: Any) = a === b

fun box(): String {
    val value = Char
    check(value === Char.identifier())
    check(sameValue(value, Char.Companion))
    check(!sameValue(value, Double))
    return "OK"
}
