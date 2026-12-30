private fun equal(left: Number?, right: Number?): Boolean = left == right

fun box(): String {
    val n: Number = 4
    if (n != 4 || 4 != n || n == 5 || !equal(n, 4)) return "int"
    if (!equal(null, null) || equal(n, null) || equal(null, n)) return "null"
    if (!equal(Long.MAX_VALUE, Long.MAX_VALUE) || equal(Long.MAX_VALUE, Long.MIN_VALUE)) return "long"
    return "OK"
}
