import kotlin.math.*

fun box(): String {
    val large = 2.0.pow(700)
    val small = 2.0.pow(-700)
    check(hypot(3 * large, 4 * large) == 5 * large)
    check(hypot(3 * small, 4 * small) == 5 * small)
    check(hypot(-0.0, 0.0).equals(0.0))
    check(hypot(Float.NaN, Float.NEGATIVE_INFINITY) == Float.POSITIVE_INFINITY)
    check(sqrt(-0.0).equals(-0.0))
    check(ln1p(-0.0).equals(-0.0) && expm1(-0.0f).equals(-0.0f))
    check(ln1p(-Double.MIN_VALUE) == -Double.MIN_VALUE)
    check(expm1(-Double.MIN_VALUE) == -Double.MIN_VALUE)
    check(abs(ln1p(expm1(-1e-9)) + 1e-9) < 1e-24)
    check(log(1.0, 1.0).isNaN() && log(0.0, 0.5) == Double.POSITIVE_INFINITY)
    check(log2(4.0f) == 2.0f && log10(10.0) == 1.0)
    return "OK"
}
