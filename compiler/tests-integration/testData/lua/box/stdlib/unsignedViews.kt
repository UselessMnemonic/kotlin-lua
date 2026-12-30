@OptIn(ExperimentalUnsignedTypes::class)
fun box(): String {
    val signed = byteArrayOf(-1, 0, 127)
    val unsigned = signed.asUByteArray()
    check(unsigned.size == 3 && unsigned[0] == 255.toUByte())
    check(unsigned.asByteArray() === signed)
    val erased: Any = unsigned
    check(erased is UByteArray)
    signed[0] = -128
    check(unsigned[0] == 128.toUByte())
    unsigned[1] = 255u
    check(signed[1] == (-1).toByte())
    val original = ubyteArrayOf(0u, 128u, 255u)
    val view = original.asByteArray()
    check(view === original.asByteArray() && view.size == 3)
    var total = 0
    for (v in view) total += v
    check(total == -129)
    view[0] = -1
    check(original[0] == 255.toUByte())
    view.copyInto(view, 1, 0, 2)
    check(original[1] == 255.toUByte() && original[2] == 128.toUByte())
    check(ByteArray(0).asUByteArray().size == 0)
    val shorts = shortArrayOf(-1, 0)
    val uShorts = shorts.asUShortArray()
    check(uShorts[0] == UShort.MAX_VALUE && uShorts.asShortArray() === shorts)
    uShorts[1] = 32768u
    check(shorts[1] == Short.MIN_VALUE)
    val ints = uintArrayOf(UInt.MAX_VALUE, 0u)
    val signedInts = ints.asIntArray()
    check(signedInts[0] == -1)
    signedInts[1] = Int.MIN_VALUE
    check(ints[1] == 2147483648u && signedInts.asUIntArray()[1] == ints[1])
    val longs = longArrayOf(-1L, 0L)
    val uLongs = longs.asULongArray()
    check(uLongs[0] == ULong.MAX_VALUE && uLongs.asLongArray() === longs)
    uLongs[1] = 9223372036854775808uL
    check(longs[1] == Long.MIN_VALUE && uLongs.copyOf()[1] == uLongs[1])
    return "OK"
}
