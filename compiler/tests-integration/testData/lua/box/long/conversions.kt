fun narrow(value: Double): Long = value.toLong()

fun box(): String {
    if (narrow(Double.NaN) != 0L || narrow(-0.5) != 0L || narrow(-1.75) != -1L) return "fraction"
    if (narrow(Double.POSITIVE_INFINITY) != Long.MAX_VALUE || narrow(Double.NEGATIVE_INFINITY) != Long.MIN_VALUE) return "infinity"
    if (narrow(9223372036854775808.0) != Long.MAX_VALUE || narrow(-9223372036854775808.0) != Long.MIN_VALUE) return "clamp"
    if (narrow(9223372036854774784.0) != 9223372036854774784L) return "near maximum"
    if (narrow(-4294967295.75) != -4294967295L || narrow(4294967296.5) != 4294967296L) return "word"
    val odd = 9007199254740993L
    if (odd.toDouble() != 9007199254740992.0 || odd.toFloat().toLong() != odd - 1L) return "precision"
    if (16777217L.toFloat().toLong() != 16777217L || (-1L).toDouble() != -1.0) return "scalar"
    if (1.5 + 2L != 3.5 || 3L / 2.0 != 1.5 || 4L.compareTo(3.5) != 1) return "mixed"
    return "OK"
}
