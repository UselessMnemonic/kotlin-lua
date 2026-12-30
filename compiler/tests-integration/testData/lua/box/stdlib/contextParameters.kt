@file:OptIn(ExperimentalContextParameters::class)

context(word: String, count: Int)
private fun result(): String {
    check(contextOf<String>() == word)
    check(contextOf<Int>() == count)
    return word.repeat(count)
}

fun box(): String {
    val text: String
    context("OK", 1) { text = result() }
    return text
}
