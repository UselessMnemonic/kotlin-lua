fun box(): String {
    check("  +.125e1  ".toDouble() == 1.25)
    check(".1234567890123456".toDouble() == 0.1234567890123456)
    check("-0".toDouble().equals(-0.0) && "-0e999".toFloat().equals(-0.0f))
    check("-1e-400".toDouble().equals(-0.0))
    check("1e309".toDouble() == Double.POSITIVE_INFINITY)
    check("+NaN".toDouble().isNaN() && "-Infinity".toFloat() == Float.NEGATIVE_INFINITY)
    check("0x1.8p1".toDouble() == 3.0 && "12.5f".toFloat() == 12.5f)
    check("16777217".toFloat().toDouble() == 16777217.0)
    for (bad in listOf("", "  ", "inf", "0x1f", ".", "1e+", "++7", "1\u0000x", "1f2", "1_0")) {
        check(bad.toDoubleOrNull() == null && bad.toFloatOrNull() == null)
        try {
            bad.toDouble()
            return "accepted $bad"
        } catch (_: NumberFormatException) {
        }
    }
    return "OK"
}
