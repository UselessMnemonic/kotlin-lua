private fun checkEmpty(text: CharSequence) {
    check(text.minOrNull() == null && text.maxOrNull() == null)
    check(text.minByOrNull { it.code } == null && text.maxByOrNull { it.code } == null)
    check(text.minWithOrNull(naturalOrder()) == null && text.maxWithOrNull(naturalOrder()) == null)
    check(text.minOfOrNull { it.code } == null && text.maxOfOrNull { it.code } == null)
    check(text.minOfWithOrNull(naturalOrder<Int>()) { it.code } == null)
    check(text.maxOfWithOrNull(naturalOrder<Int>()) { it.code } == null)
    try {
        text.min()
        error("empty minimum")
    } catch (_: NoSuchElementException) {}
    try {
        text.maxOf { it.code }
        error("empty maximum")
    } catch (_: NoSuchElementException) {}
}

private fun checkFloating(text: CharSequence) {
    check(text.minOf { if (it == 'a') Double.NaN else 1.0 }.isNaN())
    check(text.maxOf { if (it == 'a') Double.NaN else 1.0 }.isNaN())
    check(text.minOf { if (it == 'a') Float.NaN else 1f }.isNaN())
    check(text.maxOf { if (it == 'a') Float.NaN else 1f }.isNaN())
    check(1.0 / text.minOfOrNull { if (it == 'a') -0.0 else 0.0 }!! == Double.NEGATIVE_INFINITY)
    check(1.0 / text.maxOfOrNull { if (it == 'a') 0.0 else -0.0 }!! == Double.POSITIVE_INFINITY)
    check(1f / text.minOfOrNull { if (it == 'a') -0f else 0f }!! == Float.NEGATIVE_INFINITY)
    check(1f / text.maxOfOrNull { if (it == 'a') 0f else -0f }!! == Float.POSITIVE_INFINITY)
}

fun box(): String {
    checkEmpty("")
    val text: CharSequence = StringBuilder("b\u0000a\u03A9")
    check(text.min() == '\u0000' && text.max() == '\u03A9')
    check(text.minOf { it.code } == 0 && text.maxOf { it.code } == 937)
    val descending = reverseOrder<Char>()
    check(text.minWith(descending) == '\u03A9' && text.maxWith(descending) == '\u0000')
    check(text.minOfWith(reverseOrder<Int>()) { it.code } == 937)
    check(text.maxOfWith(reverseOrder<Int>()) { it.code } == 0)
    var seen = ""
    check(text.minBy { seen += it; 0 } == 'b' && seen == text.toString())
    check(text.maxBy { 0 } == 'b')
    var calls = 0
    check("q".maxBy { calls++; it.code } == 'q' && calls == 0)
    checkFloating(text)
    return "OK"
}
