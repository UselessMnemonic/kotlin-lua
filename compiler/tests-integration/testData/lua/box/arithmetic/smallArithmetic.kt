fun mixed(b: Byte, s: Short, i: Int): Boolean {
    if (b + s != -32896 || s - b != -32640 || b * s != 4194304) return false
    if (b + i != 2147483520 || i - s != -2147450880 || s * i != 0) return false
    if (b / s != 0 || s % b != 0 || i / b != 16777216 || s / -1 != 32768) return false
    if (b <= s || s >= b || b < i || i > s || s.compareTo(b) != -1) return false
    return -b == 128 && +s == -32768 && b.compareTo(b) == 0 && b.compareTo(i) == 1
}

fun box(): String {
    if (!mixed(-128, -32768, -2147483648)) return "mixed"
    var b: Byte = 127
    var s: Short = -32768
    if (b++.toInt() != 127 || b.toInt() != -128 || (--b).toInt() != 127) return "byte"
    if (s--.toInt() != -32768 || s.toInt() != 32767 || (++s).toInt() != -32768) return "short"
    return "OK"
}
