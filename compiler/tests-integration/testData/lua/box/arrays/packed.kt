fun native(a: dynamic) {
    a[0] = 73
    a[1] = 9
    a[-1] = a.size
}

fun box(): String {
    val a = arrayOf<Int?>(null, 2, null, 4, null)
    val b = arrayOfNulls<Int>(3)
    val flags = arrayOf(false, true)
    val empty = arrayOf<Int>()
    val nested = arrayOf(a, b)
    val holes = arrayOfNulls<Int>(4)
    if (holes.size != 4 || holes[0] != null || holes[3] != null) return "all null"
    if (a.size != 5 || a[0] != null || a[1] != 2 || a[2] != null || a[4] != null) return "holes"
    a[3] = null
    nested[1][0] = 7
    native(a)
    if (a[0] != 9 || a[3] != null || a.size != 5 || b.size != 3 || b[0] != 7 || b[2] != null) return "storage"
    return if (!flags[0] && flags[1] && empty.size == 0 && nested[0] === a && a !== b) "OK" else "FAIL"
}
