fun result(a: Int, b: Int, q: Int, r: Int): Boolean = a / b == q && a % b == r

class Source {
    var calls = 0
    fun next(): Int {
        calls++
        return if (calls == 1) -17 else 5
    }
}

fun box(): String {
    if (!result(-7, 3, -2, -1) || !result(7, -3, -2, 1) || !result(-7, -3, 2, -1)) return "sign"
    if (!result(-2147483648, -1, -2147483648, 0) || !result(1, -2147483648, 0, 1)) return "limits"
    val a = Source()
    val b = Source()
    if (a.next() / a.next() != -3 || b.next() % b.next() != -2) return "order"
    return if (a.calls == 2 && b.calls == 2) "OK" else "calls"
}
