fun box(): String {
    val text = "a\u0000\u03A9a"
    val cs: CharSequence = StringBuilder(text)
    check(cs.first() == 'a' && cs.last() == 'a')
    check(cs.first { it != 'a' } == '\u0000' && cs.last { it != 'a' } == '\u03A9')
    check(cs.find { it == 'x' } == null && cs.findLast { it == 'a' } == 'a')
    check(cs.single { it == '\u0000' } == '\u0000')
    check(cs.singleOrNull { it == 'a' } == null && "".firstOrNull() == null)
    check(cs.indexOfFirst { it == 'a' } == 0 && cs.indexOfLast { it == 'a' } == 3)
    check(cs.elementAtOrElse(-1) { '!' } == '!' && cs.elementAtOrNull(4) == null)
    check(text.dropWhile { it == 'a' } == "\u0000\u03A9a")
    check(text.takeLastWhile { it != '\u0000' } == "\u03A9a")
    check(cs.takeWhile { it != '\u03A9' }.toString() == "a\u0000")
    check(cs.dropLastWhile { it == 'a' }.toString() == "a\u0000\u03A9")
    check(text.filterNot { it == 'a' } == "\u0000\u03A9")
    check(cs.filterIndexed { i, _ -> i % 2 == 0 }.toString() == "a\u03A9")
    check(cs.filterTo(StringBuilder("!")) { it == 'a' }.toString() == "!aa")
    check("x\uD83D\uDE00y".reversed() == "y\uD83D\uDE00x")
    check(cs.count { it == 'a' } == 2 && cs.none { it == 'b' } && cs.all { it != 'c' })
    check(cs.foldIndexed(0) { i, acc, c -> if (c == 'a') acc + i else acc } == 3)
    check(cs.foldRight("") { c, acc -> acc + c } == "a\u03A9\u0000a")
    check(cs.reduce { _, c -> c } == 'a' && "".reduceRightOrNull { a, _ -> a } == null)
    val codes = cs.mapIndexed { i, c -> c.code + i }
    check(codes.size == 4 && codes[1] == 1 && codes[2] == 939)
    val nonNull = cs.mapNotNull { if (it == 'a') null else it }
    check(nonNull.size == 2 && nonNull[0] == '\u0000')
    val parts = text.partition { it == 'a' }
    check(parts.first == "aa" && parts.second == "\u0000\u03A9")
    check(cs.asSequence().iterator().next() == 'a')
    var visited = 0
    check(cs.onEachIndexed { i, _ -> visited += i } === cs && visited == 6)
    return "OK"
}
