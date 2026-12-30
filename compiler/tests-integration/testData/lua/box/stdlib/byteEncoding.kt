fun box(): String {
    val text = "A\u0000\u00A2\u20AC\uD83D\uDE03!"
    val encoded = text.encodeToByteArray()
    check(encoded.size == 12 && encoded[1] == 0.toByte())
    check(encoded.decodeToString() == text)
    check(text.encodeToByteArray(2, 4).decodeToString() == "\u00A2\u20AC")
    check(encoded.decodeToString(7, 11, true) == "\uD83D\uDE03")
    check(text.encodeToByteArray(4, 5).decodeToString() == "\uFFFD")
    check(byteArrayOf(-30, -126).decodeToString() == "\uFFFD")
    try {
        text.encodeToByteArray(5, 6, true)
        return "low surrogate"
    } catch (_: CharacterCodingException) {}
    try {
        encoded.decodeToString(7, 10, true)
        return "truncated"
    } catch (_: CharacterCodingException) {}
    try {
        encoded.decodeToString(2, 1)
        return "inverted"
    } catch (_: IllegalArgumentException) {}
    return "OK"
}
