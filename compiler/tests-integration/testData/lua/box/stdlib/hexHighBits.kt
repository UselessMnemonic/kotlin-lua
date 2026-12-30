@OptIn(ExperimentalUnsignedTypes::class)
fun box(): String {
    val upper = HexFormat.UpperCase
    val byte = 0x80u.toUByte()
    val short = 0x80FEu.toUShort()
    val int = 0x89ABCDEFu
    val long = 0xFEDCBA9876543210uL
    if (byte.toHexString() != "80" || "80".hexToUByte() != byte) return "UByte"
    if (short.toHexString() != "80fe" || "80FE".hexToUShort() != short) return "UShort"
    if (int.toHexString(upper) != "89ABCDEF" || "89abcdef".hexToUInt() != int) return "UInt"
    if (long.toHexString() != "fedcba9876543210" || "FEDCBA9876543210".hexToULong() != long) return "ULong"
    if (ULong.MAX_VALUE.toHexString(upper) != "FFFFFFFFFFFFFFFF") return "all bits"
    val bytes = ubyteArrayOf(0u, 128u, 255u)
    if (bytes.toHexString(1, 3) != "80ff") return "slice"
    val parsed = "0080FF".hexToUByteArray()
    if (parsed.size != bytes.size || parsed.indices.any { parsed[it] != bytes[it] }) return "array"
    return "OK"
}
