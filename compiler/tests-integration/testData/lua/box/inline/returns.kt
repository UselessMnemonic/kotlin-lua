inline fun <T, R> T.evaluate(action: (T) -> R): R = action(this)

fun find(n: Int): Int {
    val result = n.evaluate {
        if (it < 0) return 7
        if (it == 0) return@evaluate 4
        it + 1
    }
    return result + 1
}

fun box() = if (find(-1) == 7 && find(0) == 5 && find(2) == 4) "OK" else "FAIL"
