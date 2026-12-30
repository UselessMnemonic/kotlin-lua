fun box(): String {
    val text = "x\uD83D\uDE00y"
    if (text.replaceRange(1..2, "AB") != "xABy") return "UTF-16 replacement"
    if (text.removeRange(1, 3) != "xy") return "UTF-16 removal"
    if (text.replaceRange(1, 1, "_") != "x_\uD83D\uDE00y") return "insert"
    val input: CharSequence = StringBuilder("a/b/c")
    if (input.subSequence(1..3).toString() != "/b/") return "subsequence"
    if (input.replaceRange(2..2, StringBuilder("xx")).toString() != "a/xx/c") return "builder"
    if (input.removeRange(1..3).toString() != "ac") return "remove range"
    val path = input.toString()
    if (path.replaceBefore('/', "r") != "r/b/c" || path.replaceAfterLast("/", "d") != "a/b/d") return "separator"
    if (path.replaceBeforeLast("/", "r") != "r/c" || path.replaceAfter('/', "d") != "a/d") return "last"
    if (path.replaceBefore('-', "r", "missing") != "missing") return "missing"
    if (path.replaceFirstChar { 'z' } != "z/b/c") return "first char"
    if (path.replaceFirstChar { StringBuilder("zz") } != "zz/b/c") return "first sequence"
    if ("".replaceFirstChar { _: Char -> 'z' } != "") return "empty"
    try {
        return path.replaceRange(3, 1, "")
    } catch (_: IndexOutOfBoundsException) {
        return "OK"
    }
}
