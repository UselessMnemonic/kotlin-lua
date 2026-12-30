import kotlin.math.*

private fun signs() {
    check((-2.5).withSign(-0.0) == -2.5 && (-2.5).withSign(0.0) == 2.5)
    check(1.0 / 0.0.withSign(-0.0) == Double.NEGATIVE_INFINITY)
    check(1.0 / (-0.0).withSign(0) == Double.POSITIVE_INFINITY)
    check(Double.POSITIVE_INFINITY.withSign(-1) == Double.NEGATIVE_INFINITY)
    check(Double.NaN.withSign(1.0).isNaN() && abs(2.0.withSign(Double.NaN)) == 2.0)
    check(1f / 0f.withSign(-0f) == Float.NEGATIVE_INFINITY)
    check(1f / (-0f).withSign(1) == Float.POSITIVE_INFINITY)
    check((-4f).withSign(Int.MIN_VALUE) == -4f && Float.NaN.withSign(0f).isNaN())
}

private fun powers() {
    check(2.0.pow(-3) == 0.125 && (-2.0).pow(-3.0) == -0.125)
    check((-2.0).pow(4) == 16.0 && 9.0.pow(0.5) == 3.0)
    check((-1.0).pow(Int.MIN_VALUE) == 1.0)
    check((-7.0).pow(1.0 / 3.0).isNaN())
    check(Double.NaN.pow(-0.0) == 1.0 && Double.NaN.pow(-1).isNaN())
    check(1.0.pow(Double.NaN).isNaN() && (-1.0).pow(Double.POSITIVE_INFINITY).isNaN())
    check(1.0.pow(Double.NEGATIVE_INFINITY).isNaN())
    check(Double.NEGATIVE_INFINITY.pow(3) == Double.NEGATIVE_INFINITY)
    check(1.0 / Double.NEGATIVE_INFINITY.pow(-3) == Double.NEGATIVE_INFINITY)
    check(1.0 / (-0.0).pow(3) == Double.NEGATIVE_INFINITY)
    check((-0.0).pow(-3) == Double.NEGATIVE_INFINITY && (-0.0).pow(-2.0) == Double.POSITIVE_INFINITY)
    check(2f.pow(-2) == 0.25f && (-2f).pow(3f) == -8f)
    check(Float.NaN.pow(0f) == 1f && 1f.pow(Float.NaN).isNaN())
    check((-1f).pow(Float.NEGATIVE_INFINITY).isNaN())
    check(1f / (-0f).pow(3) == Float.NEGATIVE_INFINITY)
}

fun box(): String {
    signs()
    powers()
    return "OK"
}
