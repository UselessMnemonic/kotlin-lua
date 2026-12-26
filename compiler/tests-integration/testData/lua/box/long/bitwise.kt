fun shifts(value: Long, distance: Int, left: Long, signed: Long, unsigned: Long) =
    value shl distance == left && value shr distance == signed && value ushr distance == unsigned

fun box(): String {
    val low = 4294967295L
    val high = -4294967296L
    if (low.inv() != high || high and low != 0L || low or high != -1L || low xor -1L != high) return "logic"
    if (!shifts(-1L, 64, -1L, -1L, -1L)) return "zero"
    if (!shifts(-1L, -1, Long.MIN_VALUE, -1L, 1L)) return "negative"
    if (!shifts(high, 32, 0L, -1L, low)) return "word"
    if (!shifts(low, 1, 8589934590L, 2147483647L, 2147483647L)) return "carry"
    if (!shifts(-3L, 65, -6L, -2L, Long.MAX_VALUE - 1)) return "masked"
    if (!shifts(4294967297L, 31, -9223372034707292160L, 2L, 2L)) return "cross"
    return "OK"
}
