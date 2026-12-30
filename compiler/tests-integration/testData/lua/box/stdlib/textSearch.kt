fun box(): String {
    val input: CharSequence = StringBuilder("aBraCadaBrA")
    if ('B' !in input || 'b' in input || "Cad" !in input || "cad" in input) return "contains"
    if (!input.contains(StringBuilder("CA"), ignoreCase = true) || !input.contains('b', ignoreCase = true)) return "case"
    val options = listOf("rAc", "Ra")
    if (input.findAnyOf(options, ignoreCase = true) != (2 to "rAc")) return "first"
    if (input.findLastAnyOf(options, ignoreCase = true) != (9 to "Ra")) return "last"
    if (input.indexOfAny(options, startIndex = 3, ignoreCase = true) != 9) return "forward"
    if (input.lastIndexOfAny(options, startIndex = 8, ignoreCase = true) != 2) return "reverse"
    if (input.lastIndexOfAny(charArrayOf('c', 'b'), startIndex = 7, ignoreCase = true) != 4) return "chars"
    if ("abc".lastIndexOfAny(charArrayOf('a'), Int.MAX_VALUE) != 0) return "single"
    if (input.findAnyOf(emptyList()) != null || input.indexOfAny(listOf("", "x")) != 0) return "empty"
    val missing: CharSequence? = null
    if (!(missing contentEquals null) || input contentEquals missing) return "null"
    if (!input.contentEquals("abracadabra", true) || input contentEquals "abracadabra") return "content"
    if (!(input contentEquals input.toString())) return "builder"
    return "OK"
}
