class Source {
    var calls = 0
    fun next(): Double {
        calls++
        return -42.75
    }
}

fun truncate(d: Double): Int = d.toInt()
fun truncateFloat(f: Float): Int = f.toInt()

fun box(): String {
    if (truncate(2147483647.5) != 2147483647 || truncate(-2147483648.5) != -2147483648) return "limits"
    if (truncate(Double.NaN) != 0 || truncateFloat(Float.NaN) != 0) return "NaN"
    if (truncateFloat(Float.POSITIVE_INFINITY) != 2147483647 || truncate(Double.NEGATIVE_INFINITY) != -2147483648) return "infinity"
    if (truncate(0.875) != 0 || truncateFloat(-0.875f) != 0 || truncateFloat(42.75f) != 42) return "fraction"
    if (1.0 / truncate(-0.5).toDouble() != Double.POSITIVE_INFINITY) return "zero"
    val source = Source()
    if (truncate(source.next()) != -42 || source.calls != 1) return "calls"
    if (truncate(65535.75).toShort().toInt() != -1 || truncate(-129.5).toByte().toInt() != 127) return "narrow"
    return "OK"
}
