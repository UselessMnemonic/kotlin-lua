fun box(): String {
    if ("-128".toByte().toInt() != -128 || "+7F".toByte(16).toInt() != 127) return "byte"
    if ("128".toByteOrNull() != null || "-81".toByteOrNull(16) != null) return "byte overflow"
    if ("-8000".toShort(16).toInt() != -32768 || "32767".toShort().toInt() != 32767) return "short"
    if ("32768".toShortOrNull() != null || "-8001".toShortOrNull(16) != null) return "short overflow"
    if ("-2147483648".toInt() != Int.MIN_VALUE || "2147483647".toInt() != Int.MAX_VALUE) return "int"
    if ("-2147483649".toIntOrNull() != null || "2147483648".toIntOrNull() != null) return "int overflow"
    if ("-80000000".toInt(16) != Int.MIN_VALUE || "7fffffff".toInt(16) != Int.MAX_VALUE) return "hex"
    if ("-8000000000000000".toLong(16) != Long.MIN_VALUE || "8000000000000000".toLongOrNull(16) != null) return "long"
    if ("-0".toInt() != 0 || "+00101".toInt(2) != 5 || "z".toInt(36) != 35) return "radix"
    if ("٣４".toInt() != 34 || "Ｆf".toInt(16) != 255) return "unicode digits"
    if ("".toIntOrNull() != null || "+".toIntOrNull() != null || " 1".toIntOrNull() != null) return "syntax"
    if ("1_2".toIntOrNull() != null || "1e2".toIntOrNull() != null || "0x10".toIntOrNull(16) != null) return "syntax"
    try {
        return "1".toIntOrNull(37)!!.toString()
    } catch (e: IllegalArgumentException) {}
    try {
        return "255".toByte().toString()
    } catch (e: NumberFormatException) {
        return "OK"
    }
}
