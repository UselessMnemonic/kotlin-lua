fun box(): String {
    for (bits in longArrayOf(0L, Long.MIN_VALUE, 1L, 0xfffffffffffffL, 0x10000000000000L, 0x7fefffffffffffffL, 0x7ff0000000000000L)) {
        if (Double.fromBits(bits).toRawBits() != bits) return "double"
        val negative = bits or Long.MIN_VALUE
        if (Double.fromBits(negative).toBits() != negative) return "negative double"
    }
    for (bits in intArrayOf(0, Int.MIN_VALUE, 1, 0x7fffff, 0x800000, 0x7f7fffff, 0x7f800000)) {
        if (Float.fromBits(bits).toRawBits() != bits) return "float"
        val negative = bits or Int.MIN_VALUE
        if (Float.fromBits(negative).toBits() != negative) return "negative float"
    }
    if (Float.NaN.toRawBits() != 0x7fc00000 || Double.NaN.toRawBits() != 0x7ff8000000000000L) return "NaN"
    if (Float.fromBits(0x7fc00001).toBits() != 0x7fc00000) return "float NaN"
    if (Double.fromBits(0x7ff8000000000001L).toBits() != 0x7ff8000000000000L) return "double NaN"
    if (1.0.toBits() != 0x3ff0000000000000L || (-1f).toBits() != Int.MIN_VALUE + 0x3f800000) return "one"
    return "OK"
}
