import kotlin.math.*

@OptIn(ExperimentalUnsignedTypes::class)
fun box(): String {
    check(PI == 3.141592653589793 && TAU == 2 * PI && E == 2.718281828459045)

    check(abs(Int.MIN_VALUE) == Int.MIN_VALUE && (-17).absoluteValue == 17)
    check(Int.MIN_VALUE.sign == -1 && 0.sign == 0 && Int.MAX_VALUE.sign == 1)
    check(min(11, -1) == -1 && max(-11, -1) == -1)
    check(Long.MIN_VALUE.absoluteValue == Long.MIN_VALUE && abs(-17L) == 17L)
    check(Long.MIN_VALUE.sign == -1 && 0L.sign == 0 && Long.MAX_VALUE.sign == 1)
    check(min(Long.MAX_VALUE, Long.MAX_VALUE - 1) == Long.MAX_VALUE - 1)
    check(max(Long.MIN_VALUE, Long.MIN_VALUE + 1) == Long.MIN_VALUE + 1)

    check(min(UInt.MAX_VALUE, 0u) == 0u && max(1u, UInt.MAX_VALUE) == UInt.MAX_VALUE)
    check(min(ULong.MAX_VALUE, 0uL) == 0uL && max(1uL, ULong.MAX_VALUE) == ULong.MAX_VALUE)
    check(minOf(3u, 0u, 1u, UInt.MAX_VALUE) == 0u)
    check(maxOf(3uL, ULong.MAX_VALUE, 1uL, 2uL) == ULong.MAX_VALUE)

    check(1.0 / abs(-0.0) == Double.POSITIVE_INFINITY)
    check(1.0 / sign(-0.0) == Double.NEGATIVE_INFINITY)
    check(1.0 / min(0.0, -0.0) == Double.NEGATIVE_INFINITY)
    check(1.0 / max(-0.0, 0.0) == Double.POSITIVE_INFINITY)
    check(Double.NEGATIVE_INFINITY.absoluteValue == Double.POSITIVE_INFINITY)
    check(Double.NEGATIVE_INFINITY.sign == -1.0 && sign(1.5) == 1.0)
    check(Double.NaN.sign.isNaN() && abs(Double.NaN).isNaN())
    check(min(0.0, Double.NaN).isNaN() && max(Double.NaN, 0.0).isNaN())

    check(1.0f / (-0.0f).absoluteValue == Float.POSITIVE_INFINITY)
    check(1.0f / (-0.0f).sign == Float.NEGATIVE_INFINITY)
    check(1.0f / min(-0.0f, 0.0f) == Float.NEGATIVE_INFINITY)
    check(1.0f / max(0.0f, -0.0f) == Float.POSITIVE_INFINITY)
    check(abs(-1.25f) == 1.25f && sign(Float.POSITIVE_INFINITY) == 1.0f)
    check(sign(Float.NaN).isNaN() && Float.NaN.absoluteValue.isNaN())
    check(min(Float.NaN, 0.0f).isNaN() && max(0.0f, Float.NaN).isNaN())
    return "OK"
}
