inline fun snapshot(value: Int, change: () -> Unit): Int {
    change()
    return value
}

fun box(): String {
    var n = 3
    val old = snapshot(n) { n += 1 }
    val current = snapshot(n + 1) { n += 1 }
    return if (old == 3 && current == 5 && n == 5) "OK" else "FAIL"
}
