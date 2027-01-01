fun <T> passWord(x: T): T = x
fun sameWord(a: Any?, b: Any?) = a == b
fun word(x: Any?) = x as? UInt
fun describe(value: UInt?) = "value=$value"
fun box(): String {
    var b = UByte.MAX_VALUE
    var s = UShort.MAX_VALUE
    val u = UInt.MAX_VALUE
    if (b.toInt() != 255 || s.toInt() != 65535 || u.toLong() != 4294967295L) return "widen"
    if (b + s != 65790u || s * s != 4294836225u || u * u != 1u) return "product"
    if (u / 3u != 1431655765u || u % 10u != 5u || u < s || b >= s) return "unsigned"
    if (65534uL.mod(s).toInt() != 65534 || 254uL.mod(b).toInt() != 254) return "narrow modulo"
    if (4294967294uL.mod(u).toLong() != 4294967294L) return "word modulo"
    if ((u shr 31) != 1u || (u shl 33) != u - 1u || b.inv().toInt() != 0) return "shift"
    if ((u xor 7u) != u - 7u || (b and 15u.toUByte()).toInt() != 15) return "bits"
    if (u + 1uL != 4294967296uL || 1uL + u != 4294967296uL || u.toULong() != 4294967295uL) return "long"
    if (u.toInt() != -1 || (-1).toUInt() != u || (-1L).toUShort() != s || u.toUByte() != b) return "narrow"
    if (u.toDouble() != 4294967295.0 || Double.POSITIVE_INFINITY.toUInt() != u || Double.NaN.toUInt() != 0u) return "number"
    if ("$b/$s/$u" != "255/65535/4294967295") return "string"
    if (describe(null) != "value=null" || describe(u) != "value=4294967295") return "nullable"
    if (!sameWord(u, passWord(u)) || sameWord(u, -1) || sameWord(1u, 1u.toUByte()) || word(b) != null) return "boxed"
    if (word(u) != u || passWord(s) != s || passWord(b) != b) return "unbox"
    if ((++b).toInt() != 0 || (++s).toInt() != 0 || u + 1u != 0u) return "wrap"
    return "OK"
}
