fun box(): String {
    val input: CharSequence = StringBuilder("a12b34c")
    val digits = "[0-9]+".toRegex()
    if (digits !in input || !("42" matches digits) || input matches digits) return "matching"
    if (input.replace(digits, "_") != "a_b_c") return "replace"
    if (input.replaceFirst(digits, "_") != "a_b34c") return "first"
    if (input.replace(digits) { "(${it.value})" } != "a(12)b(34)c") return "transform"
    if (input.split(digits) != listOf("a", "b", "c")) return "split"
    if (input.splitToSequence(digits, limit = 2).toList() != listOf("a", "b34c")) return "sequence"
    if ("A".toRegex(RegexOption.IGNORE_CASE) !in input) return "option"
    val match = "(?<name>a)".toRegex(setOf(RegexOption.IGNORE_CASE)).find("A") ?: return "find"
    if (match.groups["name"]?.value != "A") return "group"
    return "OK"
}
