fun product(a: Int, b: Int): Int = a * b

class Source {
    var n = 0
    fun next(): Int {
        n += 1
        return n
    }
}

fun box(): String {
    val source = Source()
    if (source.next() * source.next() != 2 || source.n != 2) return "evaluation"
    if (product(2147483647, 2147483647) != 1) return "low bits"
    if (product(-2147483648, -1) != -2147483648) return "minimum"
    if (product(-2147483647, 2147483647) != -1) return "negative"
    return if (product(65536, 65536) == 0) "OK" else "wrap"
}
