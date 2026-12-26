fun apply(f: (Int) -> Int, n: Int): Int = f(n)
fun increment(): (Int) -> Int = { it + 1 }
fun unary(value: Any?): Boolean = value is Function1<*, *>
fun binary(value: Any?): Boolean = value is Function2<*, *, *>

fun requirePositive(n: Int) {
    if (n <= 0) println("unexpected")
}

fun box(): String {
    val add: (Int, Int) -> Int = { a, b -> a + b }
    val f = increment()
    val g: () -> Int = { 2 }
    val action: (Int) -> Unit = { n -> requirePositive(n) }
    action(3)
    val ok = apply(f, 2) == 3 && add.invoke(g(), f(2)) == 5 &&
            unary(f) && !unary(add) && binary(add) && !binary(g) && !unary(null)
    return if (ok) "OK" else "FAIL"
}
