fun cycle(): UIntProgression = (UInt.MAX_VALUE - 6u..UInt.MAX_VALUE step 4).reversed()

fun box(): String {
    val max = UInt.MAX_VALUE
    val top = ULong.MAX_VALUE
    var count = 0
    for (n in cycle()) {
        if (n != max - 2u - count.toUInt() * 4u) return "stored"
        count++
    }
    if (count != 2) return "count"
    for (n in (0u..<0u).reversed()) return "open"
    for (n in (top until 0uL).reversed()) return "underflow"
    for (n in 0u downTo 1u) return "descending empty"
    var sum = 0u
    for (n in 254u.toUByte()..255u.toUByte()) sum += n
    for (n in 65535u.toUShort() downTo 65534u.toUShort()) sum += n
    if (sum != 131578u) return "small"
    count = 0
    for (n in 2147483646u..2147483649u) {
        if (n != 2147483646u + count.toUInt()) return "sign"
        count++
    }
    if (count != 4) return "span"
    count = 0
    for (n in (0uL..top step Long.MAX_VALUE).reversed()) {
        if (count == 0 && n != top - 1uL || count == 1 && n != Long.MAX_VALUE.toULong() || count == 2 && n != 0uL) return "wide"
        count++
    }
    if (count != 3) return "wide count"
    count = 0
    for (n in top - 2uL..top) {
        if (n == top - 1uL) continue
        count++
    }
    if (count != 2) return "endpoint"
    try {
        for (n in 2u..1u step 0) return "body"
        return "unchecked step"
    } catch (e: IllegalArgumentException) {
        return "OK"
    }
}
