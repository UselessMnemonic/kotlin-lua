fun box(): String {
    val sum = DeepRecursiveFunction<Int, Int> { n ->
        if (n == 0) 0 else n + callRecursive(n - 1)
    }
    val outer = DeepRecursiveFunction<Int, Int> { n ->
        sum.callRecursive(n) + sum.callRecursive(2)
    }
    if (outer(1000) != 500503) return "recursive result"
    return "OK"
}
