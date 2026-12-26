fun <T> pass(value: T): T = value
fun equal(a: Any?, b: Any?) = a == b
fun unsigned(value: Any?) = value is ULong
fun safeUnsigned(value: Any?) = value as? ULong
fun hash(value: Any) = value.hashCode()

fun box(): String {
    val a = ULong.MAX_VALUE
    val boxed: Any = a
    if (!unsigned(boxed) || unsigned(-1L) || boxed is Long) return "classifier"
    if (equal(a, -1L) || equal(-1L, a) || !equal(a, 0uL - 1uL)) return "equality"
    if (pass(a) + 1uL != 0uL || (boxed as ULong).toLong() != -1L) return "unbox"
    if (!a.equals(boxed) || a.equals(-1L) || a.hashCode() != hash(a)) return "explicit"
    val maybe: ULong? = a
    if (pass(maybe) != a || safeUnsigned(boxed) != a || safeUnsigned(-1L) != null) return "nullable"
    val values = arrayOf(a, 1uL)
    if (values[0] != a || !unsigned(values[1])) return "array"
    var total = 0uL
    for (value in values) total += value
    if (total != 0uL) return "loop"
    if (hash(a) != 0 || hash(4294967296uL) != 1) return "hash"
    return "OK"
}
