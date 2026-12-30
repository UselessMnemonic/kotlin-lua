private fun render(value: Any?): String = value.toString()

fun box(): String {
    check(Double.POSITIVE_INFINITY.toString() == "Infinity")
    check(Double.NEGATIVE_INFINITY.toString() == "-Infinity")
    check(Double.NaN.toString() == "NaN")
    check(Float.POSITIVE_INFINITY.toString() == "Infinity")
    check(Float.NEGATIVE_INFINITY.toString() == "-Infinity")
    check(Float.NaN.toString() == "NaN")
    check(render(Double.POSITIVE_INFINITY) == "Infinity")
    check(render(Float.NEGATIVE_INFINITY) == "-Infinity")
    check(render(Double.NaN) == "NaN")
    check(render(null) == "null")
    check(render(1.5) == "1.5")
    return "OK"
}
