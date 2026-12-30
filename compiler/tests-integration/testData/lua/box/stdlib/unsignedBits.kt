fun box(): String {
    val byte = 0x81u.toUByte()
    if (byte.countOneBits() != 2 || byte.rotateLeft(1) != 3u.toUByte()) return "byte"
    val short = 0x8001u.toUShort()
    if (short.rotateRight(-1) != 3u.toUShort() || short.takeHighestOneBit() != 0x8000u.toUShort()) return "short"
    if (0u.countLeadingZeroBits() != 32 || UInt.MAX_VALUE.takeLowestOneBit() != 1u) return "int"
    if (1uL.rotateRight(1).countTrailingZeroBits() != 63 || ULong.MAX_VALUE.countOneBits() != 64) return "long"
    return "OK"
}
