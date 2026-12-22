// EXPECTED: -2147483648
fun box() = add(2147483647, 1)
fun add(a: Int, b: Int) = a + b
