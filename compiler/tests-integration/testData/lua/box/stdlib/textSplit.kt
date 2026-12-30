fun box(): String {
    if (" a  ".split(" ") != listOf("", "a", "", "")) return "spaces"
    if ("abc".split("") != listOf("", "a", "b", "c", "")) return "empty delimiter"
    if ("".split("") != listOf("", "")) return "empty input"
    if ("abba".split("b", "bb") != listOf("a", "", "a")) return "priority"
    if ("abba".split("bb", "b") != listOf("a", "a")) return "long first"
    if ("aXbxc".split('x', ignoreCase = true, limit = 2) != listOf("a", "bxc")) return "limit"
    if ("aXbxc".splitToSequence('x', 'X').toList() != listOf("a", "b", "c")) return "chars"
    if ("a,,b,".splitToSequence(",", limit = 1).toList() != listOf("a,,b,")) return "one"
    val source = StringBuilder("a,b")
    val parts = source.splitToSequence(",", ";")
    if (parts.toList() != listOf("a", "b")) return "builder"
    source.append(";c")
    if (parts.toList() != listOf("a", "b", "c")) return "reiterable"
    if ("abcd".substring(1..2) != "bc") return "substring"
    if ("ab".indexOfAny(charArrayOf('b')) != 1) return "single char"
    try {
        "a".split(',', limit = -1)
        return "negative"
    } catch (_: IllegalArgumentException) {
        return "OK"
    }
}
