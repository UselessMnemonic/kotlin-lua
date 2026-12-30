private fun interface Order<T> {
    fun compare(a: T, b: T): Int
}

private fun order(compare: (Int, Int) -> Int): Order<Int> = Order(compare)

fun box(): String {
    var calls = 0
    val compare = { a: Int, b: Int -> calls++; a - b }
    val first = order(compare)
    val second = Order(compare)
    check(first.compare(41, 1) == 40 && calls == 1)
    check(first == second && first.hashCode() == second.hashCode())
    check(first != Order<Int> { a, b -> b - a })
    return "OK"
}
