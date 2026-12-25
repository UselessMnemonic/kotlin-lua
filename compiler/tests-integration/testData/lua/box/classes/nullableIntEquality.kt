class Score(val value: Int?) {
    fun isOne() = value == 1
    fun matches(other: Int?) = value == other
}

fun box(): String {
    val empty = Score(null)
    val one = Score(1)
    val ok = one.isOne() && !empty.isOne() && empty.value != 1 && 1 == one.value &&
            empty.matches(null) && !one.matches(null) && one.matches(1) && !one.matches(2)
    return if (ok) "OK" else "FAIL"
}
