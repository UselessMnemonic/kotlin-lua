fun box(): String {
    val text = "..k.!."
    if (text.trim('.', '!') != "k") return "characters"
    if (text.trimStart('.') != "k.!." || text.trimEnd('.') != "..k.!") return "edges"
    if (text.trim { it == '.' } != "k.!") return "predicate"
    if (text.trim { true } != "" || "".trim('x') != "") return "empty"
    val source: CharSequence = StringBuilder("_a_")
    if (source.trim('_').toString() != "a") return "sequence"
    if (source.trimStart { it == '_' }.toString() != "a_" || source.trimEnd { it == '_' }.toString() != "_a")
        return "sequence predicates"
    if ("a".padStart(3) != "  a" || "a".padEnd(3, 'b') != "abb") return "padding"
    if (source.padStart(1).toString() != "_a_" || source.padEnd(4, 'Ω').toString() != "_a_Ω") return "sequence padding"
    if ("\uD83D\uDE00".padStart(3, '.') != ".\uD83D\uDE00") return "utf16"
    try {
        "".padStart(-1)
        return "negative"
    } catch (_: IllegalArgumentException) {}
    return checkText()
}

private fun blankLength(value: CharSequence?): Int =
    if (value.isNullOrBlank()) -1 else value.length

private fun emptyLength(value: CharSequence?): Int =
    if (value.isNullOrEmpty()) -1 else value.length

private fun checkText(): String {
    val absent: String? = null
    if (absent.orEmpty() != "" || "a".orEmpty() != "a") return "orEmpty"
    if (blankLength(null) != -1 || blankLength(" \t") != -1 || blankLength("a") != 1) return "isNullOrBlank"
    if (emptyLength(null) != -1 || emptyLength("") != -1 || emptyLength(" ") != 1) return "isNullOrEmpty"
    var calls = 0
    if ("a".ifEmpty { calls++; "b" } != "a" || "".ifEmpty { calls++; "b" } != "b") return "ifEmpty"
    if ("a".ifBlank { calls++; "b" } != "a" || "\t".ifBlank { calls++; "b" } != "b") return "ifBlank"
    if (calls != 2) return "eager defaults"
    if (!"true".toBooleanStrict() || "false".toBooleanStrict()) return "strict"
    if ("false".toBooleanStrictOrNull() != false || "TRUE".toBooleanStrictOrNull() != null) return "strict null"
    try {
        " true".toBooleanStrict()
        return "strict whitespace"
    } catch (_: IllegalArgumentException) {}
    val text: CharSequence = StringBuilder("Abc")
    if (text.commonPrefixWith("ab", true) != "Ab" || text.commonSuffixWith("BC", true) != "bc") return "case"
    val pair = "\uD83D\uDE00"
    if (!pair.hasSurrogatePairAt(0) || pair.hasSurrogatePairAt(-1) || pair.hasSurrogatePairAt(1)) return "pair"
    if (pair.commonPrefixWith("\uD83D\uDE01") != "" || pair.commonSuffixWith("\uD83E\uDE00") != "") return "split"
    return "OK"
}
