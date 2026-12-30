@OptIn(ExperimentalUnsignedTypes::class)
fun box(): String {
    val bytes = byteArrayOf(0, Byte.MIN_VALUE, -1)
    val uBytes = bytes.toUByteArray()
    bytes[1] = 0
    if (uBytes[0] != 0.toUByte() || uBytes[1] != 128.toUByte() || uBytes[2] != UByte.MAX_VALUE) return "UByte"
    val byteCopy = uBytes.toByteArray()
    uBytes[2] = 0u
    if (byteCopy[1] != Byte.MIN_VALUE || byteCopy[2] != (-1).toByte()) return "Byte"

    val shorts = shortArrayOf(Short.MIN_VALUE, -1)
    val uShorts = shorts.toUShortArray()
    shorts[0] = 0
    if (uShorts[0] != 32768.toUShort() || uShorts[1] != UShort.MAX_VALUE) return "UShort"
    val shortCopy = uShorts.toShortArray()
    uShorts[1] = 0u
    if (shortCopy[0] != Short.MIN_VALUE || shortCopy[1] != (-1).toShort()) return "Short"

    val ints = intArrayOf(Int.MIN_VALUE, -1)
    val uInts = ints.toUIntArray()
    ints[0] = 0
    if (uInts[0] != 0x80000000u || uInts[1] != UInt.MAX_VALUE) return "UInt"
    val intCopy = uInts.toIntArray()
    uInts[1] = 0u
    if (intCopy[0] != Int.MIN_VALUE || intCopy[1] != -1) return "Int"

    val longs = longArrayOf(Long.MIN_VALUE, -1L, 0x123456789abcdefL)
    val uLongs = longs.toULongArray()
    longs[0] = 0L
    if (uLongs[0] != 0x8000000000000000uL || uLongs[1] != ULong.MAX_VALUE) return "ULong"
    val longCopy = uLongs.toLongArray()
    uLongs[1] = 0uL
    if (longCopy[0] != Long.MIN_VALUE || longCopy[1] != -1L || longCopy[2] != longs[2]) return "Long"

    if (byteArrayOf().toUByteArray().toByteArray().size != 0) return "empty"
    return "OK"
}
