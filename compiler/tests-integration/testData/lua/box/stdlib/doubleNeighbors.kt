import kotlin.math.*

fun box(): String {
    check(1.0.nextDown() == 0.9999999999999999)
    check(1.0.nextUp() == 1.0000000000000002)
    check((-1.0).nextDown() == -1.0000000000000002)
    check((-1.0).nextUp() == -0.9999999999999999)
    check(2.0.ulp == 4.440892098500626E-16)
    check(Double.NaN.ulp.isNaN() && Double.NaN.nextDown().isNaN())
    check(Double.POSITIVE_INFINITY.nextDown() == Double.MAX_VALUE)
    check(Double.NEGATIVE_INFINITY.nextUp() == -Double.MAX_VALUE)
    check(Double.MAX_VALUE.nextUp() == Double.POSITIVE_INFINITY)
    check(Double.NEGATIVE_INFINITY.ulp == Double.POSITIVE_INFINITY)
    check(0.0.nextDown() == -Double.MIN_VALUE)
    check((-0.0).nextUp() == Double.MIN_VALUE)
    check(1.0 / 0.0.nextTowards(-0.0) == Double.NEGATIVE_INFINITY)
    check(1.0 / Double.MIN_VALUE.nextDown() == Double.POSITIVE_INFINITY)
    check(1.0 / (-Double.MIN_VALUE).nextUp() == Double.NEGATIVE_INFINITY)
    check(2.2250738585072014E-308.nextDown() == 2.225073858507201E-308)
    check(Double.MIN_VALUE.ulp == Double.MIN_VALUE)
    check(1.0.nextTowards(Double.NaN).isNaN())
    check(1.0.nextTowards(2.0) == 1.0.nextUp())
    return "OK"
}
