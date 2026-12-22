fun difference(a: Int, b: Int) = a - b

fun box(): String {
    var x = 10
    val delta = difference(x, if (x > 0) {
        x = 3
        x
    } else 0)
    return if (delta == 7 && x == 3) "OK" else "FAIL"
}
