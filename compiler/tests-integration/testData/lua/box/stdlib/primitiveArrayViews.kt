@OptIn(ExperimentalUnsignedTypes::class)
fun box(): String {
    val array = intArrayOf(1, 2, 2)
    val list = array.asList()
    if (list !is RandomAccess || list.size != 3 || list.indexOf(2) != 1 || list.lastIndexOf(2) != 2) return "indices"
    val sub = list.subList(1, 3)
    val snapshot = array.slice(1..2)
    array[1] = 3
    if (list[1] != 3 || sub[0] != 3 || snapshot[0] != 2) return "alias"
    if (list != listOf(1, 3, 2) || list.hashCode() != array.contentHashCode()) return "structural"
    try {
        list[-1]
        return "negative"
    } catch (_: IndexOutOfBoundsException) {}
    try {
        list[3]
        return "end"
    } catch (_: IndexOutOfBoundsException) {}
    if (intArrayOf().asList().iterator().hasNext()) return "empty"
    if (byteArrayOf(-1).asList()[0] != (-1).toByte()) return "byte"
    if (shortArrayOf(-2).asList()[0] != (-2).toShort()) return "short"
    if (longArrayOf(Long.MIN_VALUE).asList().iterator().next() != Long.MIN_VALUE) return "long"
    if (booleanArrayOf(false, true).asList().indexOf(false) != 0) return "boolean"
    val letters: List<Any?> = charArrayOf('A').asList()
    if ('A' !in letters || 65 in letters) return "char"
    val floating = doubleArrayOf(Double.NaN, 0.0, -0.0).asList()
    if (floating.indexOf(Double.NaN) != 0 || floating.indexOf(-0.0) != 2) return "double"
    if (Float.NaN !in floatArrayOf(Float.NaN).asList()) return "float"
    val unsigned = uintArrayOf(UInt.MAX_VALUE)
    val view: List<Any?> = unsigned.asList()
    if (view[0] != UInt.MAX_VALUE || -1 in view) return "uint"
    unsigned[0] = 2u
    if (view[0] != 2u || 2 in view) return "uint alias"
    if (ubyteArrayOf(UByte.MAX_VALUE).asList()[0] != UByte.MAX_VALUE) return "ubyte"
    if (ushortArrayOf(UShort.MAX_VALUE).asList()[0] != UShort.MAX_VALUE) return "ushort"
    if (ulongArrayOf(ULong.MAX_VALUE).asList()[0] != ULong.MAX_VALUE) return "ulong"
    return "OK"
}
