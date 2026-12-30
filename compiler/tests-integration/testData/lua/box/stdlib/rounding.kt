import kotlin.math.*

fun box(): String {
    check(ceil(-0.1).equals(-0.0) && floor(-0.0).equals(-0.0))
    check(round(-0.5).equals(-0.0) && round(0.5).equals(0.0))
    check(round(1.5) == 2.0 && round(2.5) == 2.0)
    check(round(0.49999999999999994) == 0.0)
    check((-1.5).roundToInt() == -1 && 2.5.roundToLong() == 3L)
    check(Double.POSITIVE_INFINITY.roundToInt() == Int.MAX_VALUE)
    check(Double.NEGATIVE_INFINITY.roundToLong() == Long.MIN_VALUE)
    check(truncate(-0.1f).equals(-0.0f) && round(-3.5f) == -4.0f)
    try {
        Double.NaN.roundToLong()
        return "NaN"
    } catch (_: IllegalArgumentException) {
        return "OK"
    }
}
