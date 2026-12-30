fun box(): String {
    if ("+٢٥٥".toUByte() != UByte.MAX_VALUE || "٢٥٦".toUByteOrNull() != null) return "byte"
    if ("ＦｆＦｆ".toUShort(16) != UShort.MAX_VALUE || "10000".toUShortOrNull(16) != null) return "short"
    val convert: String.(Int) -> UInt? = String::toUIntOrNull
    if ("４２９４９６７２９５".convert(10) != UInt.MAX_VALUE || "4294967296".toUIntOrNull() != null) return "int"
    if ("＋1".toULongOrNull() != null || "１８４４６７４４０７３７０９５５１６１５".toULong() != ULong.MAX_VALUE) return "long"
    if ("18446744073709551616".toULongOrNull() != null || "-0".toUIntOrNull() != null) return "invalid"
    for (radix in 2..36) {
        if (UInt.MAX_VALUE.toString(radix).toUInt(radix) != UInt.MAX_VALUE) return "uint radix $radix"
        if (ULong.MAX_VALUE.toString(radix).toULong(radix) != ULong.MAX_VALUE) return "ulong radix $radix"
    }
    return "OK"
}
