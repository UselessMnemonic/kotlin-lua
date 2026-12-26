fun mixed(n: Int, b: Byte, s: Short, x: Long): Boolean =
    n + x == 4294967296L && x - b == 4294967296L && s - x == -4294967297L &&
            n < x && x > s && b.toLong() == -1L && n.compareTo(x) < 0

fun box(): String {
    val low = 4294967295L
    if (!mixed(1, -1, -2, low)) return "mixed"
    if (low + 1L != 4294967296L || 4294967296L - 1L != low) return "carry"
    val min = Long.MIN_VALUE
    val max = Long.MAX_VALUE
    if (max + 1L != min || min - 1L != max || -min != min) return "wrap"
    if (-low != -4294967295L || +low != low || -4294967296L + low != -1L) return "negate"
    if (low.toInt() != -1 || low.toByte().toInt() != -1 || low.toShort().toInt() != -1) return "narrow"
    var n = max
    if (n++ != max || n != min || --n != max) return "update"
    return "OK"
}
