@file:OptIn(ExperimentalUnsignedTypes::class)

fun copyWords(vararg values: UInt) = values
fun isWordArray(value: Any) = value is UIntArray

fun box(): String {
    val bytes = UByteArray(2) { (255 + it).toUByte() }
    val shorts = ushortArrayOf(UShort.MAX_VALUE, 0u)
    val words = UIntArray(3) { UInt.MAX_VALUE - it.toUInt() }
    val longs = ULongArray(2)
    if (bytes[0] != UByte.MAX_VALUE || bytes[1].toInt() != 0 || shorts[0].toInt() != 65535) return "small"
    if (longs[1] != 0uL || UShortArray(1)[0].toInt() != 0 || UIntArray(1)[0] != 0u) return "zero"
    longs[0] = ULong.MAX_VALUE
    if (ulongArrayOf(*longs)[0] != ULong.MAX_VALUE || ubyteArrayOf(*bytes).size != 2) return "spread"
    if (!isWordArray(words) || isWordArray(intArrayOf()) || isWordArray(shorts)) return "kind"
    val copy = copyWords(0u, *words)
    var sum = 0u
    for ((i, value) in words.withIndex()) {
        if (i == 0) words[1] = 0u
        sum += value
    }
    if (sum != UInt.MAX_VALUE - 3u || copy[2] != UInt.MAX_VALUE - 1u) return "loop"
    try {
        return words[3].toString()
    } catch (e: IndexOutOfBoundsException) {
        return "OK"
    }
}
