// EXPECTED: 2147483647
fun box() = subtract(-2147483648, 1)
fun subtract(a: Int, b: Int) = a - b
