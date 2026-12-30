@OptIn(ExperimentalUnsignedTypes::class)
fun box(): String {
    val original = arrayOf<String?>("a", null)
    val merged = original + arrayOf("b") + listOf(null, "c")
    val appended = merged.plusElement(null)
    if (appended.size != 6 || appended[0] != "a" || appended[1] != null || appended[2] != "b") return "object prefix"
    if (appended[3] != null || appended[4] != "c" || appended[5] != null) return "object suffix"
    original[0] = null
    if (appended[0] != "a") return "alias"

    val bytes = listOf(0, 127, 128, 255).map { it.toByte() }.toByteArray()
    val joined = bytes + byteArrayOf(5) + 6.toByte() + listOf(7.toByte())
    if (joined.size != 7 || joined[2] != Byte.MIN_VALUE || joined[3].toInt() != -1) return "bytes"
    if (joined[4].toInt() != 5 || joined[5].toInt() != 6 || joined[6].toInt() != 7) return "append"
    if (bytes.size != 4 || emptyList<Byte>().toByteArray().size != 0) return "size"

    val chars = arrayOf('x', 'y').toCharArray() + listOf('z')
    if (chars[0] != 'x' || chars[2] != 'z') return "chars"
    val unsigned = arrayOf(UInt.MAX_VALUE).toUIntArray() + 0u + listOf(2u).toUIntArray() + listOf(3u)
    if (unsigned[0] != UInt.MAX_VALUE || unsigned[1] != 0u || unsigned[2] != 2u || unsigned[3] != 3u) return "unsigned"
    if (listOf(Long.MIN_VALUE).toLongArray()[0] != Long.MIN_VALUE) return "long"
    return "OK"
}
