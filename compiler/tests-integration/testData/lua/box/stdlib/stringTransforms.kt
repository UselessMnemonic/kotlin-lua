fun box(): String {
    val s = "a😀\u0000"
    val chars = s.toCharArray()
    if (chars.size != 4 || !chars[1].isHighSurrogate() || !chars[2].isLowSurrogate()) return "surrogates"
    if (chars.concatToString() != s || chars.concatToString(0, 1) != "a") return "copy"
    chars[0] = 'X'
    if (s[0] != 'a' || chars.concatToString(1, 2) != "\uD83D") return "identity"
    val dest = charArrayOf('b', 'c', 'd')
    if (s.toCharArray(dest, 1, 1, 3) !== dest || dest.concatToString() != "b😀") return "destination"
    try {
        s.toCharArray(dest, 1)
        return "bounds"
    } catch (_: IndexOutOfBoundsException) {}
    if (dest.concatToString() != "b😀") return "partial write"
    if (s.repeat(2) != s + s || s.repeat(0) != "") return "repeat"
    if ("aaaaa".replace("aa", "b") != "bba" || "xy".replace("", ":") != ":x:y:") return "replace"
    if (s.replace("😀", "") != "a\u0000" || "aba".replaceFirst('A', 'x', true) != "xba") return "first"
    if ("(abc)".removeSurrounding("(", ")") != "abc" || "!".removeSurrounding("!") != "!") return "remove"
    if ("a.b.c".substringAfterLast('.') != "c" || s.substringBefore("😀") != "a") return "delimiter"
    if (!"\t\u00a0".isBlank() || "\u3000 a\n".trim() != "a") return "trim"
    if (s.drop(1).dropLast(1) != "😀" || s.take(10) != s || s.takeLast(1) != "\u0000") return "take"
    return "OK"
}
