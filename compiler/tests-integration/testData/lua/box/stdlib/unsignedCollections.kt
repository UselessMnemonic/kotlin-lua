@file:OptIn(ExperimentalUnsignedTypes::class)

private fun checkType(value: Any): Boolean = value is Iterable<*> && value is Collection<*> && value !is MutableCollection<*>

private fun matches(values: Collection<*>, expected: Any?, wrong: Any?): Boolean {
    return values.size == 2 && !values.isEmpty() && expected in values && wrong !in values &&
            values.containsAll(listOf(expected, expected)) && !values.containsAll(listOf(expected, wrong)) &&
            null !in values
}

fun box(): String {
    val bytes = ubyteArrayOf(1u, UByte.MAX_VALUE)
    val shorts = ushortArrayOf(1u, UShort.MAX_VALUE)
    val ints = uintArrayOf(1u, UInt.MAX_VALUE)
    val longs = ulongArrayOf(1uL, ULong.MAX_VALUE)
    if (bytes.isEmpty() || 1u.toUByte() !in bytes || !bytes.containsAll(listOf(UByte.MAX_VALUE))) return "direct"
    if (!matches(bytes, UByte.MAX_VALUE, 1u)) return "byte"
    if (!matches(shorts, UShort.MAX_VALUE, 1)) return "short"
    if (!matches(ints, UInt.MAX_VALUE, 1uL)) return "int"
    if (!matches(longs, ULong.MAX_VALUE, 1L)) return "long"
    val view = intArrayOf(1, -1).asUIntArray()
    if (!matches(view, UInt.MAX_VALUE, -1)) return "view"
    if (!checkType(view) || !checkType(bytes) || checkType(intArrayOf())) return "type"
    return "OK"
}
