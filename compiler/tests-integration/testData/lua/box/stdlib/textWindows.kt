fun box(): String {
    val source: CharSequence = StringBuilder("abcdefg")
    if (source.slice(2..4).toString() != "cde") return "range"
    if (source.slice(listOf(4, 1, 1)).toString() != "ebb") return "indices"
    if ("abc".slice(2 downTo 0) != "cba" || "abc".slice(2..1) != "") return "string"
    if (source.chunked(3) != listOf("abc", "def", "g")) return "chunks"
    if (source.chunked(3) { it.length } != listOf(3, 3, 1)) return "lengths"
    if (source.chunkedSequence(3).toList() != source.chunked(3)) return "chunk sequence"
    var calls = 0
    val chunks = source.chunkedSequence(3) { calls++; it.toString() }
    if (calls != 0 || chunks.first() != "abc" || calls != 1) return "lazy"
    if (source.windowed(4, 2, true) != listOf("abcd", "cdef", "efg", "g")) return "overlap"
    if (source.windowedSequence(2, 3).toList() != listOf("ab", "de")) return "gap"
    val expected = listOf(7, 2)
    if (source.windowed(Int.MAX_VALUE, 5, true) { it.length } != expected) return "overflow"
    if (source.windowedSequence(Int.MAX_VALUE, 5, true) { it.length }.toList() != expected) return "sequence overflow"
    try {
        return source.windowedSequence(1, 0).first()
    } catch (_: IllegalArgumentException) {
        return "OK"
    }
}
