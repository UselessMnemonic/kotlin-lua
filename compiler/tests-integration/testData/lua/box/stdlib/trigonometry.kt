import kotlin.math.*

fun box(): String {
    check(sin(-0.0).equals(-0.0) && tan(-0.0f).equals(-0.0f))
    check(cos(0.0) == 1.0 && acos(1.0f) == 0.0f)
    check(asin(2.0).isNaN() && sin(Float.POSITIVE_INFINITY).isNaN())
    check(atan(Double.POSITIVE_INFINITY) == PI / 2)
    check(atan2(-0.0, 1.0).equals(-0.0))
    check(atan2(0.0, -1.0) == PI && atan2(-0.0, -1.0) == -PI)
    check(atan2(1.0f, -1.0f) == (3 * PI / 4).toFloat())
    return "OK"
}
