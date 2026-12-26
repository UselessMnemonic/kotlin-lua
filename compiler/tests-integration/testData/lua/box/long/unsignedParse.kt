fun box(): String {
    if ("255".toUByte().toInt() != 255 || "+00065535".toUShort() != UShort.MAX_VALUE) return "narrow"
    if ("256".toUByteOrNull() != null || "65536".toUShortOrNull() != null) return "narrow overflow"
    if ("4294967295".toUInt() != UInt.MAX_VALUE || "4294967296".toUIntOrNull() != null) return "word"
    if ("18446744073709551615".toULong() != ULong.MAX_VALUE || "18446744073709551616".toULongOrNull() != null) return "wide"
    if ("100000000000000000000".toULongOrNull() != null) return "multiply"
    if ("-0".toUIntOrNull() != null || "".toULongOrNull() != null || "+".toUByteOrNull() != null) return "sign"
    if (" 4".toUIntOrNull() != null || "3_4".toUShortOrNull() != null || "0xff".toUIntOrNull(16) != null) return "syntax"
    if ("fF".toUByte(16).toInt() != 255 || "101".toUInt(2) != 5u || "z".toUShort(36).toInt() != 35) return "base"
    if ("ffffffffffffffff".toULong(16) != ULong.MAX_VALUE || "10000000000000000".toULongOrNull(16) != null) return "hex"
    try {
        return "1".toUIntOrNull(37)!!.toString()
    } catch (e: IllegalArgumentException) {}
    try {
        return "-1".toULong().toString()
    } catch (e: NumberFormatException) {
        return "OK"
    }
}
