fun division(a: Long, b: Long, quotient: Long, remainder: Long) =
    a / b == quotient && a % b == remainder && quotient * b + remainder == a

fun box(): String {
    val min = Long.MIN_VALUE
    val max = Long.MAX_VALUE
    val low = 4294967295L
    if (max * max != 1L || min * -1 != min || low * low != -8589934591L) return "product"
    if (!division(min, -1L, min, 0L) || !division(min, min, 1L, 0L)) return "minimum"
    if (!division(max, min, 0L, max) || !division(min, 3L, -3074457345618258602L, -2L)) return "sign"
    if (!division(max, low, 2147483648L, 2147483647L)) return "word"
    if (!division(9007199254740993L, -2L, -4503599627370496L, 1L)) return "precision"
    if (max / 2 != 4611686018427387903L || 7 % min != 7L || 3 * low != 12884901885L) return "mixed"
    return "OK"
}
