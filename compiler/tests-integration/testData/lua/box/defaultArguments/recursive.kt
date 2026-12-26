fun recurse(n: Int, extra: Int = if (n > 0) recurse(n - 1) else 2): Int =
    if (n == 5) recurse(4) else extra + 1

fun box(): String = if (recurse(5) == 7) "OK" else "FAIL"
