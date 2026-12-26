fun kind(value: Any): Int = when (value) {
    is ByteArray -> 1
    is ShortArray -> 2
    is IntArray -> 3
    is Array<*> -> 4
    else -> 0
}

fun sum(vararg values: Byte): Int {
    var total = 0
    for (value in values) total += value
    return total
}

fun collect(vararg values: Short) = values

fun box(): String {
    val bytes = ByteArray(3)
    val shorts = ShortArray(2)
    if (bytes[2].toInt() != 0 || shorts[0].toInt() != 0) return "zero"
    if (kind(bytes) != 1 || kind(shorts) != 2 || kind(intArrayOf()) != 3 || kind(arrayOf<Byte>()) != 4) return "type"
    val b = ByteArray(3) { (it + 126).toByte() }
    val s = ShortArray(3) { (it + 32766).toShort() }
    for (i in b.indices) bytes[i] = b[i]
    if (sum() != 0 || sum(-1, *bytes, 2) != 126) return "spread"
    val copy = collect(*s, -1)
    var total = 0
    for ((i, value) in s.withIndex()) {
        if (i == 0) s[1] = -1
        total += i + value
    }
    if (total != 0 || copy[1].toInt() != 32767 || kind(copy) != 2) return "mutation"
    if (collect().size != 0 || byteArrayOf(1, 2).size != 2 || shortArrayOf(3)[0].toInt() != 3) return "factory"
    try {
        bytes[-1] = 1
        return "write"
    } catch (e: IndexOutOfBoundsException) {}
    try {
        return if (shorts[shorts.size].toInt() == 0) "zero" else "read"
    } catch (e: IndexOutOfBoundsException) {}
    return "OK"
}
