@file:OptIn(ExperimentalUnsignedTypes::class)

fun box(): String {
    val a = arrayOf<Int?>(1, null, 3, null)
    if (a.copyInto(a, 1, 0, 3) !== a || a[1] != 1 || a[2] != null || a[3] != 3) return "right"
    a.copyInto(a, startIndex = 1)
    if (a[0] != 1 || a[1] != null || a[2] != 3 || a[3] != 3) return "left"
    a.fill(null, 2)
    val b = a.copyOfRange(1, 4)
    if (b.size != 3 || b.any { it != null }) return "holes"
    val c = a.copyOf(6)
    a.fill(4)
    if (c.size != 6 || c[0] != 1 || c[1] != null || c[5] != null) return "resize"
    val ints = intArrayOf(1, 2, 3)
    ints.copyInto(ints, 3, 3, 3)
    if (ints.copyOfRange(3, 3).size != 0 || ints.copyOf(5)[4] != 0) return "padding"
    try { ints.copyInto(ints, Int.MAX_VALUE); return "offset" } catch (_: IndexOutOfBoundsException) {}
    try { ints.copyInto(ints, 1); return "overflow" } catch (_: IndexOutOfBoundsException) {}
    try { ints.fill(0, -1); return "negative" } catch (_: IndexOutOfBoundsException) {}
    try { ints.fill(0, 2, 1); return "reversed" } catch (_: IllegalArgumentException) {}
    try { return "end" + ints.copyOfRange(1, 4).size } catch (_: IndexOutOfBoundsException) {}
    if (ints[0] != 1 || ints[1] != 2 || ints[2] != 3) return "partial write"
    val flags = booleanArrayOf(true, false).copyOf()
    if (!flags[0] || flags[1]) return "boolean"
    if (longArrayOf(9007199254740993L).copyOf()[0] != 9007199254740993L) return "long"
    if (uintArrayOf(UInt.MAX_VALUE, 0u).copyOf(1)[0] != UInt.MAX_VALUE) return "unsigned"
    val chars = CharArray(2)
    chars.fill('x')
    if (chars.copyOf()[1] != 'x') return "char"
    return "OK"
}
