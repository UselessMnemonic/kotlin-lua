fun floats(vararg values: Float) = values
fun kind(value: Any) = when (value) {
    is FloatArray -> 1
    is DoubleArray -> 2
    else -> 0
}

fun round(value: Double): Double = floatArrayOf(value.toFloat())[0].toDouble()

fun box(): String {
    val scalar = 16777217.toFloat()
    val f = FloatArray(2) { scalar + it }
    val d = DoubleArray(2) { scalar + it.toDouble() }
    if (kind(f) != 1 || kind(d) != 2 || kind(arrayOf(scalar)) != 0) return "kind"
    if (f[0] != 16777216f || f[1] != 16777218f || d[0] != 16777217.0) return "initializer"
    val copy = floats(scalar, *f, scalar)
    f[0] = 0.1f
    if (copy[0] != 16777216f || copy[1] != 16777216f || copy[3] != 16777216f) return "spread"
    if (f[0].toDouble() != 0.10000000149011612 || round(16777219.0) != 16777220.0) return "round"
    if (round(7.006492321624085E-46) != 0.0 || round(1.401298464324817E-45) != 1.401298464324817E-45) return "subnormal"
    if (1.0 / round(-1.0E-100) != Double.NEGATIVE_INFINITY || 1.0 / round(-0.0) >= 0) return "sign"
    if (!round(Double.NaN).isNaN() || round(3.4028235677973366E38) != Double.POSITIVE_INFINITY) return "special"
    if (round(-Double.MAX_VALUE) != Double.NEGATIVE_INFINITY || !round(3.4028234663852886E38).isFinite()) return "overflow"
    val zeros = FloatArray(2)
    if (zeros[0] != 0f || DoubleArray(1)[0] != 0.0) return "zero"
    var total = 0.0
    for ((i, value) in doubleArrayOf(1.5, 2.5).withIndex()) total += i + value
    return if (total == 5.0) "OK" else "iteration"
}
