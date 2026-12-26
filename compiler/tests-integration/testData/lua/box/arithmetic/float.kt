fun scalar(f: Float, i: Int, d: Double): String {
    if (f.toDouble() != 16777216.0 || d.toFloat().toDouble() != d || i.toFloat() != 1f) return "conversion"
    if (f + 1f - f != 1f || i + f - f != 1f) return "precision"
    if (0.1f + d != 0.2 || d + 0.1f != 0.2) return "literal"
    if (i - 0.5f != 0.5f || i * 1.5f != 1.5f || 1f / 2 != 0.5f || -3.5f % 2 != -1.5f) return "mixed"
    if (f <= i || i >= f || f.compareTo(d) != 1 || (-0f).compareTo(0f) != -1) return "comparison"
    if (Float.NaN == Float.NaN || Float.NaN.compareTo(Float.POSITIVE_INFINITY) != 1) return "nan"
    if (!Float.NaN.isNaN() || Float.NaN.isInfinite() || Float.NaN.isFinite()) return "classification"
    if (Float.NEGATIVE_INFINITY.isFinite() || !Float.POSITIVE_INFINITY.isInfinite()) return "infinity"
    if (!d.isFinite() || d.isInfinite() || d.isNaN() || !Double.NaN.isNaN()) return "double"
    if (Float.MIN_VALUE <= 0f || !Float.MAX_VALUE.isFinite()) return "limits"
    return "OK"
}

fun box() = scalar(16777216f, 1, 0.1)
