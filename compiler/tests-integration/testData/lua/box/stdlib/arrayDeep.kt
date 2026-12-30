@file:OptIn(ExperimentalUnsignedTypes::class)

fun box(): String {
    val leaf = arrayOf(null, 1)
    val values = arrayOf<Any?>(leaf, null, leaf, uintArrayOf(UInt.MAX_VALUE))
    val copy = arrayOf<Any?>(arrayOf(null, 1), null, arrayOf(null, 1), uintArrayOf(UInt.MAX_VALUE))
    if (!(values contentDeepEquals copy) || values.contentDeepHashCode() != copy.contentDeepHashCode()) return "deep"
    if (values.contentDeepToString() != "[[null, 1], null, [null, 1], [4294967295]]") return "shared"
    leaf[1] = null
    if (values contentDeepEquals copy) return "mutation"
    val cycle = arrayOfNulls<Any>(2)
    cycle[0] = cycle
    if (cycle.contentDeepToString() != "[[...], null]") return "cycle"
    val absent: Array<Any>? = null
    if (!(absent contentDeepEquals null) || absent.contentDeepHashCode() != 0 || absent.contentDeepToString() != "null") return "null"
    return "OK"
}
