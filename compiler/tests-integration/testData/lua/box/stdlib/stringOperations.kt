private class Text(private val text: String) : CharSequence {
    var reads = 0
    override val length: Int get() {
        reads++
        return text.length
    }
    override fun get(index: Int) = text[index]
    override fun subSequence(startIndex: Int, endIndex: Int) = text.subSequence(startIndex, endIndex)
}

fun box(): String {
    val text = Text("A\u0000😀B")
    var result = ""
    for (i in text.indices.reversed() step 2) result += text[i]
    if (text.reads != 1 || result != "B\uD83DA") return "indices"
    if (5 in text.indices || 0 !in text.indices || text.reads != 3) return "membership"
    if (text.substring(2, 4) != "😀" || text.substring(4) != "B") return "sequence"
    val s = "😀abc"
    if (s.substring(1, 2) != "\uDE00" || s.substring(2) != "abc") return "slice"
    if (s.substring(5).isNotEmpty() || s.isEmpty() || "".lastIndex != -1) return "empty"
    if (s.getOrNull(-1) != null || s.getOrNull(5) != null || s.getOrNull(0) != '\uD83D') return "nullable"
    var fallback = 0
    if (s.getOrElse(4) { fallback++; '?' } != 'c' || fallback != 0) return "lazy"
    if (s.getOrElse(5) { it.toChar() }.code != 5) return "fallback"
    try {
        s.substring(-1, 0)
        return "bounds"
    } catch (_: IndexOutOfBoundsException) {}
    return "OK"
}
