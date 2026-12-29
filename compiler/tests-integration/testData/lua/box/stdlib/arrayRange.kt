@file:OptIn(ExperimentalUnsignedTypes::class)

fun box(): String {
    val values = arrayOf<Int?>(1, null)
    var calls = 0
    if (values.getOrElse(1) { calls++; 9 } != null || calls != 0) return "null slot"
    if (values.getOrElse(-1) { calls++; it } != -1 || calls != 1) return "fallback"
    if (values.getOrNull(2) != null || values.getOrNull(0) != 1) return "bounds"
    val flags = BooleanArray(1)
    if (flags.getOrNull(0) != false || flags.getOrNull(-1) != null) return "boolean bounds"
    if (flags.getOrElse(0) { calls++; true } || calls != 1) return "false slot"
    val chars = charArrayOf('K')
    if (chars.getOrNull(0) != 'K' || chars.getOrNull(1) != null) return "char bounds"
    if (chars.getOrElse(-1) { calls++; 'X' } != 'X' || calls != 2) return "char fallback"
    val numbers = intArrayOf(1, 2)
    if (numbers.getOrNull(-1) != null || numbers.getOrNull(2) != null) return "primitive bounds"
    if (numbers.getOrElse(2) { it + 3 } != 5 || numbers.getOrElse(0) { 7 } != 1) return "primitive fallback"
    val bytes = byteArrayOf(-128)
    val shorts = shortArrayOf(32767)
    if (bytes.getOrNull(-1) != null || shorts.getOrNull(1) != null) return "narrow bounds"
    if (bytes.getOrElse(0) { 0 }.toInt() != -128 || shorts.getOrElse(1) { -1 }.toInt() != -1) return "narrow fallback"
    val floats = floatArrayOf(0.5f)
    if (floats.getOrNull(1) != null || floats.getOrElse(-1) { 1.5f } != 1.5f) return "float bounds"
    if (doubleArrayOf(0.25).getOrNull(0) != 0.25) return "double bounds"
    val longs = longArrayOf(9007199254740993L)
    if (longs.getOrNull(1) != null || longs.getOrNull(0) != 9007199254740993L) return "long bounds"
    if (longs.getOrElse(-1) { Long.MIN_VALUE } != Long.MIN_VALUE) return "long fallback"
    val words = uintArrayOf(UInt.MAX_VALUE)
    if (words.getOrNull(0) != UInt.MAX_VALUE || words.getOrNull(-1) != null) return "unsigned bounds"
    if (words.getOrElse(1) { 5u } != 5u || ulongArrayOf(1uL).getOrNull(0) != 1uL) return "unsigned fallback"
    return "OK"
}
