fun collect(vararg xs: Int?): Array<out Int?> = xs

fun change(a: Array<Int?>): Int {
    a[0] = 7
    return 9
}

fun box(): String {
    val a = arrayOf<Int?>(1, null)
    val b = collect(*a, change(a), *a, null)
    val c = arrayOf(*b, *collect())
    if (b.size != 6 || c.size != 6 || c[0] != 1 || c[2] != 9 || c[3] != 7) return "order"
    if (c[1] != null || c[4] != null || c[5] != null) return "nil"
    val copy = collect(*a)
    a[0] = 5
    return if (copy[0] == 7 && collect().size == 0) "OK" else "FAIL"
}
