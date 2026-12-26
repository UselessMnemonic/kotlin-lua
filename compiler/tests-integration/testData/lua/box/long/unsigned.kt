fun sum(a: ULong, b: ULong) = a + b
fun box(): String {
    val max = ULong.MAX_VALUE
    val top = 1uL shl 63
    if (sum(max, 1uL) != 0uL || max - top != Long.MAX_VALUE.toULong()) return "wrap"
    if (top.toLong() != Long.MIN_VALUE || (-1).toULong() != max) return "convert"
    if (top <= 1uL || max.compareTo(top) != 1 || 0uL >= top) return "order"
    if (max * max != 1uL || (max shr 63) != 1uL || (1uL shl 64) != 1uL) return "bits"
    if ((top or 7uL) and 15uL != 7uL || (top xor max) != top.inv()) return "logical"
    if (max / top != 1uL || max % top != top - 1uL) return "high"
    if (max / 3uL != 6148914691236517205uL || max % 10uL != 5uL) return "divide"
    if (max.toString() != "18446744073709551615" || top.toString() != "9223372036854775808") return "decimal"
    if (max.toDouble() != 18446744073709551616.0 || top.toFloat().toULong() != top) return "float"
    if (Double.NaN.toULong() != 0uL || (-1.0).toULong() != 0uL || Double.POSITIVE_INFINITY.toULong() != max) return "clamp"
    if (9223372036854777856.0.toULong() != top + 2048uL) return "precision"
    var n = max
    n++
    if (n != 0uL || --n != max) return "inc"
    return "OK"
}
