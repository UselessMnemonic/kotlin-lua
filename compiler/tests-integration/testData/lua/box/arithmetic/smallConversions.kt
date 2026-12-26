class Source {
    var calls = 0
    fun next(): Int {
        calls++
        return 65535
    }
    fun toByte(): Byte = 7
}

@Suppress("REDUNDANT_CALL_OF_CONVERSION_METHOD") // Exercise identity conversions too.
fun matches(value: Int, lowByte: Int, lowShort: Int): Boolean {
    val b = value.toByte()
    val s = value.toShort()
    return b.toInt() == lowByte && s.toInt() == lowShort &&
            s.toByte() == b && b.toShort().toInt() == lowByte &&
            b.toByte() == b && s.toShort() == s && value.toInt() == value
}

fun box(): String {
    if (!matches(128, -128, 128) || !matches(-129, 127, -129)) return "byte"
    if (!matches(32768, 0, -32768) || !matches(-32769, -1, 32767)) return "short"
    if (!matches(2147483647, -1, -1) || !matches(-2147483648, 0, 0)) return "limits"
    val source = Source()
    if (source.toByte().toInt() != 7) return "member"
    if (source.next().toShort().toByte().toInt() != -1 || source.calls != 1) return "receiver"
    return "OK"
}
