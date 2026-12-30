private interface Source<T> {
    fun read(): T
}

private open class Letters : Source<Char> {
    override fun read(): Char = 'a'
}

private class MoreLetters : Letters() {
    override fun read(): Char = super.read()
}

private class Optional : Source<Char?> {
    override fun read(): Char? = null
}

private fun <T> result(source: Source<T>): T = source.read()

fun box(): String {
    val letters = MoreLetters()
    check(letters.read() == 'a')
    check(result(letters) == 'a')
    val erased: Any = result(letters)
    check(erased is Char && erased == 'a')
    check(result(Optional()) == null)
    val chars = charArrayOf('a', 'b', 'c').iterator()
    check(chars.nextChar() == 'a' && chars.next() == 'b')
    val iterator: Iterator<Char> = chars
    check(iterator.next() == 'c')
    return "OK"
}
