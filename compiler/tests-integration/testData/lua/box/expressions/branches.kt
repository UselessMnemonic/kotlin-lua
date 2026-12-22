fun choose(flag: Boolean): String {
    var result = "FAIL"
    if (flag) {
        val x = 1
        if (x == 1) result = "OK"
    } else {
        result = "wrong branch"
    }
    return result
}
fun box() = choose(true)
