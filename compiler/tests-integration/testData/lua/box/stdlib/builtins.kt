fun box(): String {
    if (emptyArray<String>().size != 0) return "empty"

    val flags = BooleanArray(3)
    if (flags[1]) return "default"
    flags[1] = true
    if (!flags[1] || booleanArrayOf(true, false)[1]) return "factory"
    if (BooleanArray(3) { it == 2 }[0]) return "init"

    val chars = arrayOfNulls<Char>(2)
    chars[1] = 'z'
    if (chars[0] != null || chars[1] != 'z') return "char"

    if (Int.MAX_VALUE != 2147483647 || Char.MAX_VALUE.code != 65535) return "constants"
    if (Throwable("test").message != "test") return "throwable"
    return "OK"
}
