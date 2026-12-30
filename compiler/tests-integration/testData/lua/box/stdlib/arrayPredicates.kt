@OptIn(ExperimentalStdlibApi::class, ExperimentalUnsignedTypes::class)
fun box(): String {
    if (!emptyArray<Int>().allDistinct() || !intArrayOf().allEqual() || !uintArrayOf().isSorted()) return "empty"
    if (!intArrayOf(1).allDistinctBy { error("singleton") }) return "singleton"
    if (arrayOf(null, "a", null).allDistinct() || !arrayOf<String?>(null, null).allEqual()) return "nullable"
    if (booleanArrayOf(false, true, false).allDistinct()) return "boolean"
    val bytes = ByteArray(256) { it.toByte() }
    if (!bytes.allDistinct() || !bytes.asUByteArray().allDistinct()) return "distinct bytes"
    bytes[255] = bytes[0]
    if (bytes.allDistinct() || bytes.asUByteArray().allDistinct()) return "duplicate bytes"
    if (doubleArrayOf(Double.NaN, Double.NaN).allDistinct() || !floatArrayOf(Float.NaN, Float.NaN).allEqual()) return "nan"
    if (doubleArrayOf(-0.0, 0.0).allEqual() || !floatArrayOf(0f, -0f).allDistinct()) return "zero"
    if (!doubleArrayOf(-0.0, 0.0, Double.NaN).isSorted() || floatArrayOf(0f, -0f).isSorted()) return "total order"
    if (!uintArrayOf(UInt.MAX_VALUE, 1u, 1u).isSortedDescending()) return "unsigned"
    if (!charArrayOf('b', 'a').isSortedWith(reverseOrder())) return "comparator"
    if (!arrayOf(null, 1, 3).isSortedBy { it } || !arrayOf(3, 1, null).isSortedByDescending { it }) return "null order"
    val values = intArrayOf(1, 3, 4, 2)
    var calls = 0
    if (values.allDistinctBy { calls++; it % 2 } || calls != 2) return "distinct selector"
    calls = 0
    if (values.allEqualBy { calls++; it % 2 } || calls != 3) return "equal selector"
    return "OK"
}
