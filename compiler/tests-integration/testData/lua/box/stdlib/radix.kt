fun box(): String {
    if (0.toString(2) != "0" || 0L.toString(36) != "0") return "zero"
    if (63.toString(radix = 8) != "77" || 35L.toString(36) != "z") return "digits"
    if (Byte.MIN_VALUE.toString(16) != "-80" || Short.MIN_VALUE.toString(16) != "-8000") return "narrow"
    if (Int.MIN_VALUE.toString(16) != "-80000000") return "min int"
    if (Long.MIN_VALUE.toString(16) != "-8000000000000000") return "min long"
    if (UByte.MAX_VALUE.toString(16) != "ff" || UShort.MAX_VALUE.toString(16) != "ffff") return "narrow unsigned"
    if (UInt.MAX_VALUE.toString(10) != "4294967295" || UInt.MAX_VALUE.toString(36) != "1z141z3") return "uint"
    if (ULong.MAX_VALUE.toString(10) != "18446744073709551615" || ULong.MAX_VALUE.toString(36) != "3w5e11264sgsf") return "ulong"
    if (ULong.MAX_VALUE.toString(2).length != 64) return "width"
    for (base in 2..36) {
        if (Int.MIN_VALUE.toString(base).toInt(base) != Int.MIN_VALUE) return "int round trip $base"
        if (Long.MIN_VALUE.toString(base).toLong(base) != Long.MIN_VALUE) return "long round trip $base"
    }
    try {
        1.toString(1)
        return "small radix"
    } catch (_: IllegalArgumentException) {}
    try {
        0uL.toString(37)
        return "large radix"
    } catch (_: IllegalArgumentException) {}
    return "OK"
}
