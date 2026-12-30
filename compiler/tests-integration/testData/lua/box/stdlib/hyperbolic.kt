import kotlin.math.*

fun box(): String {
    check(sinh(-0.0).equals(-0.0) && tanh(-0.0f).equals(-0.0f))
    check(asinh(-0.0).equals(-0.0) && atanh(-0.0).equals(-0.0))
    check(cosh(-0.0) == 1.0 && acosh(1.0) == 0.0)
    check(sinh(711.0) == Double.POSITIVE_INFINITY)
    check(asinh(Double.MAX_VALUE).isFinite() && acosh(Double.MAX_VALUE).isFinite())
    check(atanh(1.0) == Double.POSITIVE_INFINITY && atanh(-1.0) == Double.NEGATIVE_INFINITY)
    check(cbrt(-0.0).equals(-0.0) && cbrt(-27.0f) == -3.0f)
    check(cbrt(Double.MIN_VALUE) == 1.7031839360032603E-108)
    check(abs(cbrt(2.0f.pow(-149)) - 1.1190347E-15f) < 2e-22f)
    check(cbrt(Double.NEGATIVE_INFINITY) == Double.NEGATIVE_INFINITY)
    check(abs(cbrt(Double.MAX_VALUE) - 5.643803094122362E102) <= 2.0 * 5.643803094122362E102.ulp)
    return "OK"
}
