fun box(): String {
    val source = StringBuilder("a\r\nb\nc\r")
    val lines = source.lineSequence()
    if (lines.toList() != listOf("a", "b", "c", "")) return "delimiters"
    source.append("d")
    if (lines.toList() != listOf("a", "b", "c", "d")) return "reiteration"
    val iterator = "".lineSequence().iterator()
    if (!iterator.hasNext() || !iterator.hasNext() || iterator.next() != "" || iterator.hasNext()) return "empty"
    try {
        iterator.next()
        return "past end"
    } catch (_: NoSuchElementException) {
    }
    val input = source.toString().prependIndent("  ")
    if (input.trimIndent() != "a\nb\nc\nd") return "indent"
    if (input.replaceIndent("  |").trimMargin() != "a\nb\nc\nd") return "margin"
    if (input.replaceIndentByMargin("!", "b") != "  a\n!\n  c\n  d") return "replacement"
    try {
        input.trimMargin(input.substring(0, 1))
        return "blank margin"
    } catch (_: IllegalArgumentException) {
        return "OK"
    }
}
