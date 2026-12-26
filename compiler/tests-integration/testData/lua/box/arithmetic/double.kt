fun equal(x: Double?, y: Double?) = x == y

fun calculate(x: Double, y: Double, zero: Double): String {
    if (x + y != -1.5 || x - y != -5.5 || x * y != -7.0 || x / y != -1.75 || x % y != -1.5) return "arithmetic"
    if (x >= y || y <= x || !(x < y && y > x)) return "order"
    val nan = zero / zero
    val inf = y / zero
    if (nan == nan || nan <= y || nan > y || inf <= 1.7976931348623157E308) return "ieee"
    if (!equal(-0.0, zero) || equal(nan, nan) || equal(zero, null) || !equal(null, null)) return "nullable"
    if (nan.compareTo(inf) != 1 || nan.compareTo(nan) != 0 || zero.compareTo(-0.0) != 1) return "compareTo"
    if (y / -0.0 >= zero || y / (-y % y) >= zero) return "negative zero"
    var z = -x
    if (z++ != 3.5 || --z != 3.5 || +z != 3.5) return "updates"
    return "OK"
}

fun box(): String {
    val positive = 0.0
    val negative = -0.0
    if (1.0 / positive != Double.POSITIVE_INFINITY || 1.0 / negative != Double.NEGATIVE_INFINITY) return "zero literals"
    if (Double.MIN_VALUE <= positive || Double.MAX_VALUE >= Double.POSITIVE_INFINITY) return "limits"
    if (equal(Double.NaN, Double.NaN)) return "NaN constant"
    return calculate(-3.5, 2.0, positive)
}
