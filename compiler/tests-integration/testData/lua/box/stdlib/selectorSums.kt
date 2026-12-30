@file:OptIn(ExperimentalUnsignedTypes::class)
@file:Suppress("DEPRECATION")

fun box(): String {
    val nullable = arrayOf(1, null, 2, null)
    var calls = 0
    val sum = nullable.sumBy {
        calls++
        it ?: -1
    }
    if (sum != 1 || calls != 4) return "nullable"
    if (intArrayOf(Int.MAX_VALUE, 1).sumBy { it } != Int.MIN_VALUE) return "signed overflow"
    if (uintArrayOf(UInt.MAX_VALUE, 1u).sumBy { it } != 0u) return "unsigned overflow"
    if (doubleArrayOf(1.5, 2.25).sumByDouble { it } != 3.75) return "double"
    val iterable: Iterable<Int> = listOf(1, 2, 3)
    if (iterable.sumBy { it * 2 } != 12 || iterable.sumByDouble { it * 0.5 } != 3.0) return "iterable"
    return "OK"
}
