fun asserted(value: Boolean?): Int = try {
    if (value!!) 1 else 2
} catch (e: NullPointerException) {
    3
}

fun validate(a: Boolean, b: Boolean): Int = try {
    require(a)
    check(b)
    0
} catch (e: IllegalArgumentException) {
    if (e.message != null) 1 else -1
} catch (e: IllegalStateException) {
    2
}

fun box(): String {
    val ok = asserted(true) == 1 && asserted(false) == 2 && asserted(null) == 3 &&
            validate(true, true) == 0 && validate(false, false) == 1 && validate(true, false) == 2
    return if (ok) "OK" else "FAIL"
}
