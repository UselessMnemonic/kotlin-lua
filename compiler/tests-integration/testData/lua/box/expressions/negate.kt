fun negate(x: Int) = -x
fun box() = if (negate(-2147483648) == -2147483648 && negate(2) == -2) "OK" else "FAIL"
