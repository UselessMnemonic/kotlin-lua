private fun Double.Companion.number(n: Int) = n.toDouble()
private fun Float.Companion.number(n: Int) = n.toFloat()
private fun identity(value: Any): Any = value

fun box(): String {
    val double = identity(Double)
    val float = identity(Float)
    check(double !== float)
    check(double is Double.Companion && float is Float.Companion)
    check(double === Double.Companion && float === Float.Companion)
    check(double.number(2) == 2.0 && float.number(3) == 3f)
    check(Double.MAX_VALUE > Float.MAX_VALUE && Double.POSITIVE_INFINITY > Double.MAX_VALUE)
    return "OK"
}
