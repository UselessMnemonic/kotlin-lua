class Reading(private val __index: Int) {
    private fun offset() = __index

    var amount = 0
        get() = field + offset()
        set(value) { field = value + 1 }

    fun end() = amount
}

fun box(): String {
    val a = Reading(3)
    a.amount = 10
    a.amount = a.end()
    return if (a.amount == 18) "OK" else "FAIL"
}
