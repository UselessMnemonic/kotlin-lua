private fun checkDouble(nan: Double, zero: Double, negativeZero: Double): String? {
    if (!nan.equals(nan) || nan == nan) return "Double NaN"
    if (zero.equals(negativeZero) || negativeZero.equals(zero) || zero != negativeZero) return "Double signed zero"
    if (!negativeZero.equals(negativeZero) || !zero.equals(zero)) return "Double zero"
    if (nan.equals(null) || zero.equals("0")) return "Double other"
    if (!Double.POSITIVE_INFINITY.equals(Double.POSITIVE_INFINITY)) return "Double infinity"
    return null
}

private fun checkFloat(nan: Float, zero: Float, negativeZero: Float): String? {
    if (!nan.equals(nan) || nan == nan) return "Float NaN"
    if (zero.equals(negativeZero) || negativeZero.equals(zero) || zero != negativeZero) return "Float signed zero"
    if (!negativeZero.equals(negativeZero) || !zero.equals(zero)) return "Float zero"
    if (nan.equals(null) || zero.equals("0")) return "Float other"
    if (!Float.POSITIVE_INFINITY.equals(Float.POSITIVE_INFINITY)) return "Float infinity"
    return null
}

private fun <T> identical(left: T, right: T): Boolean = left === right
private fun equal(left: Any?, right: Any?): Boolean = left == right

private fun checkErased(nan: Double, zero: Double, negativeZero: Double): String? {
    if (identical(nan, nan) || !equal(nan, nan)) return "erased NaN"
    if (!identical(zero, negativeZero) || equal(zero, negativeZero)) return "erased signed zero"
    return null
}

fun box(): String =
    checkErased(Double.NaN, 0.0, -0.0) ?:
    checkDouble(Double.NaN, 0.0, -0.0) ?: checkFloat(Float.NaN, 0.0f, -0.0f) ?: "OK"
