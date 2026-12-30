@OptIn(ExperimentalUnsignedTypes::class)
fun box(): String {
    val absent: Array<String>? = null
    if (absent.contentHashCode() != 0 || absent.contentToString() != "null") return "null"
    if (byteArrayOf().contentHashCode() != 1 || byteArrayOf().contentToString() != "[]") return "empty"
    val objects = arrayOf("a", null, "b", null)
    if (objects.contentHashCode() != listOf("a", null, "b", null).hashCode()) return "object hash"
    if (objects.contentToString() != "[a, null, b, null]") return "holes"
    if (objects.joinToString(":", limit = 2) { it ?: "-" } != "a:-:...") return "join limit"
    if (intArrayOf(1, -2).contentHashCode() != 990 || intArrayOf(1, -2).contentToString() != "[1, -2]") return "int"
    if (booleanArrayOf(true, false).contentToString() != "[true, false]") return "boolean"
    if (charArrayOf('x', 'y').contentToString() != "[x, y]" || charArrayOf('a').contentHashCode() != 128) return "char"
    if (longArrayOf(Long.MIN_VALUE).contentHashCode() != 31 + Long.MIN_VALUE.hashCode()) return "long"
    if (doubleArrayOf(Double.NaN, -0.0).contentHashCode() != listOf(Double.NaN, -0.0).hashCode()) return "double"
    if (floatArrayOf(Float.NaN).contentHashCode() != 31 + Float.NaN.hashCode()) return "float"

    val missing: UIntArray? = null
    if (missing.contentHashCode() != 0 || missing.contentToString() != "null") return "unsigned null"
    if (ubyteArrayOf(0u, 255u).contentToString() != "[0, 255]") return "ubyte"
    if (ushortArrayOf(UShort.MAX_VALUE).contentToString() != "[65535]") return "ushort"
    if (uintArrayOf(UInt.MAX_VALUE).contentHashCode() != intArrayOf(-1).contentHashCode()) return "uint hash"
    if (uintArrayOf(UInt.MAX_VALUE).contentToString() != "[4294967295]") return "uint"
    if (ulongArrayOf(ULong.MAX_VALUE).contentToString() != "[18446744073709551615]") return "ulong"
    return "OK"
}
