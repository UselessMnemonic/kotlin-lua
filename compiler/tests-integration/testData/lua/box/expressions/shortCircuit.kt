fun test(flag: Boolean): String {
    var count = 0
    val a = flag && if (!flag) {
        count += 1
        false
    } else true
    val b = !flag || if (!flag) {
        count += 2
        true
    } else false
    return if (!a && b && count == 0) "OK" else "FAIL"
}

fun box() = test(false)
