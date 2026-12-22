fun fibonacci(n: Int): Int = if (n < 2) n else fibonacci(n - 1) + fibonacci(n - 2)

fun even(n: Int): Boolean = n == 0 || odd(n - 1)
fun odd(n: Int): Boolean = n != 0 && even(n - 1)

fun box(): String = if (fibonacci(8) == 21 && even(8) && odd(7)) "OK" else "FAIL"
