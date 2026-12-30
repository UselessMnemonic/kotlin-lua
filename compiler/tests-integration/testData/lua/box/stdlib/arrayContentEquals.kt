@OptIn(ExperimentalUnsignedTypes::class)
fun box(): String {
    val missing: ByteArray? = null
    if (!(missing contentEquals null) || missing.contentEquals(byteArrayOf()) || byteArrayOf().contentEquals(missing)) return "null"
    if (!byteArrayOf(-1, 127).contentEquals(byteArrayOf(-1, 127))) return "byte"
    if (shortArrayOf(2).contentEquals(shortArrayOf(2, 0))) return "short"
    if (intArrayOf(1, 2).contentEquals(intArrayOf(2, 1))) return "int"
    if (!longArrayOf(Long.MIN_VALUE).contentEquals(longArrayOf(Long.MIN_VALUE))) return "long"
    if (booleanArrayOf(false).contentEquals(booleanArrayOf(true))) return "boolean"
    if (!charArrayOf('a', '\uD800').contentEquals(charArrayOf('a', '\uD800'))) return "char"
    if (!floatArrayOf(Float.NaN).contentEquals(floatArrayOf(Float.NaN))) return "float NaN"
    if (floatArrayOf(-0.0f).contentEquals(floatArrayOf(0.0f))) return "float zero"
    if (!doubleArrayOf(Double.NaN).contentEquals(doubleArrayOf(Double.NaN))) return "double NaN"
    if (doubleArrayOf(-0.0).contentEquals(doubleArrayOf(0.0))) return "double zero"
    if (!arrayOf("a", null, "b", null).contentEquals(arrayOf("a", null, "b", null))) return "holes"
    if (!arrayOf(Double.NaN).contentEquals(arrayOf(Double.NaN))) return "boxed NaN"
    if (arrayOf(-0.0).contentEquals(arrayOf(0.0))) return "boxed zero"
    if (arrayOf(intArrayOf(1)).contentEquals(arrayOf(intArrayOf(1)))) return "shallow"
    val absent: UByteArray? = null
    if (!absent.contentEquals(null) || absent.contentEquals(ubyteArrayOf())) return "unsigned null"
    if (!ubyteArrayOf(255u).contentEquals(byteArrayOf(-1).asUByteArray())) return "ubyte"
    if (ushortArrayOf(1u).contentEquals(ushortArrayOf(2u))) return "ushort"
    if (!uintArrayOf(UInt.MAX_VALUE).contentEquals(uintArrayOf(UInt.MAX_VALUE))) return "uint"
    if (!ulongArrayOf(ULong.MAX_VALUE).contentEquals(ulongArrayOf(ULong.MAX_VALUE))) return "ulong"
    return "OK"
}
