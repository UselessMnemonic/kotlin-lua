fun collect(vararg values: Long) = values
fun isLongArray(value: Any) = value is LongArray

fun box(): String {
    val zero = LongArray(2)
    if (zero[0] != 0L || zero[1] != 0L || collect().size != 0) return "zero"
    val base = 9007199254740992L
    val a = LongArray(3) { base + it }
    val b = collect(-1L, *a)
    if (!isLongArray(b) || isLongArray(arrayOf(0L)) || isLongArray(intArrayOf())) return "kind"
    var sum = 0L
    for ((i, x) in a.withIndex()) {
        if (i == 0) a[1] = 0L
        sum += x
    }
    if (sum != 18014398509481986L || b[2] != 9007199254740993L) return "copy"
    if (longArrayOf(Long.MIN_VALUE)[0] != Long.MIN_VALUE) return "factory"
    try {
        zero[2] = 0L
        return "bounds"
    } catch (e: IndexOutOfBoundsException) {}
    return "OK"
}
