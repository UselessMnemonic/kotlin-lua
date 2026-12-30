fun box(): String {
    val text = buildString { append("ab"); append('!'); append(42) }
    if (text != "ab!42") return "buildString"
    if (buildString(1) { appendLine(21) } != "21\n") return "appendLine"

    val b = StringBuilder(1)
    val out: Appendable = b
    out.append(null).append('x').append("123", 1, 3)
    if (b.toString() != "nullx23") return "append"
    val s: CharSequence = b
    if (s.length != 7 || s[4] != 'x' || s.subSequence(3, 5) != "lx") return "sequence"
    b.deleteRange(0, 4).insert(1, "yz").setRange(3, 5, "01")
    b[0] = 'X'
    if (b.toString() != "Xyz01" || b.indexOf("yz") != 1 || b.lastIndexOf("01") != 3) return "edit"
    b.trimToSize()
    b.setLength(7)
    if (b.length != 7 || b[6] != '\u0000') return "length"
    b.clear().append("a\uD83D\uDE00b").reverse()
    if (b.toString() != "b\uD83D\uDE00a") return "reverse"
    val chars = CharArray(4)
    b.toCharArray(chars)
    if (chars.concatToString() != b.toString()) return "copy"
    try {
        b[b.length]
        return "bounds"
    } catch (_: IndexOutOfBoundsException) {}
    return "OK"
}
