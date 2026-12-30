private fun <T : Comparable<T>> clamp(x: T, lo: T?, hi: T?): T = x.coerceIn(lo, hi)

fun box(): String {
    check((-1).coerceAtLeast(0) == 0 && 9L.coerceAtMost(7L) == 7L)
    check(8.toByte().coerceIn(0, 3) == 3.toByte())
    check(UInt.MAX_VALUE.coerceIn(2u, 3u) == 3u)
    check(0uL.coerceAtLeast(ULong.MAX_VALUE) == ULong.MAX_VALUE)
    check(Double.NaN.coerceIn(0.0, 1.0).isNaN())
    check(clamp("a", "b", null) == "b" && clamp(10, null, 2) == 2)
    try {
        0.coerceIn(2, 1)
        return "inverted"
    } catch (_: IllegalArgumentException) {}
    return "OK"
}
