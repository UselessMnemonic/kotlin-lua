private class Item(val rank: Int) : Comparable<Item> {
    override fun compareTo(other: Item): Int = rank.compareTo(other.rank)
}

private fun references() {
    val first = Item(2)
    val items = arrayOf(first, Item(1), Item(2))
    check(items.max() === first)
    check(items.minOrNull() === items[1])
    check(items.maxBy { it.rank } === first)
    check(items.minWith(compareByDescending<Item> { it.rank }) === first)
    check(items.maxOf { it.rank } == 2)
    check(items.maxOfWith(naturalOrder<Int>()) { it.rank } == 2)
    val values = arrayOf<Int?>(1, null, 3, null)
    check(values.minWith(nullsFirst<Int>()) == null)
    check(values.maxWithOrNull(nullsFirst<Int>()) == 3)
    var visits = 0
    val ranks = values.minOf {
        visits++
        it ?: -1
    }
    check(ranks == -1 && visits == values.size)
    var singletonVisits = 0
    val only = arrayOf(first).minBy {
        singletonVisits++
        it.rank
    }
    check(only === first && singletonVisits == 0)
}

private fun primitives() {
    val ints = intArrayOf(Int.MAX_VALUE, 0, Int.MIN_VALUE)
    check(ints.min() == Int.MIN_VALUE && ints.maxOrNull() == Int.MAX_VALUE)
    check(ints.minOfWithOrNull(reverseOrder<Int>()) { it } == Int.MAX_VALUE)
    check(longArrayOf(Long.MAX_VALUE, Long.MIN_VALUE).min() == Long.MIN_VALUE)
    check(charArrayOf('z', 'a').max() == 'z')
    check(booleanArrayOf(true, false).minBy { if (it) 1 else 0 } == false)
    check(intArrayOf().maxOrNull() == null)
    check(emptyArray<String>().minOfOrNull { it.length } == null)
    try {
        intArrayOf().min()
        error("empty minimum")
    } catch (_: NoSuchElementException) {}
    check(doubleArrayOf(2.0, Double.NaN, 1.0).max().isNaN())
    check(arrayOf(Float.NaN, 1.0f).min().isNaN())
    check(1.0 / doubleArrayOf(0.0, -0.0).min() == Double.NEGATIVE_INFINITY)
    check(1.0 / arrayOf(-0.0, 0.0).max() == Double.POSITIVE_INFINITY)
    check(ints.minOf { if (it == 0) Double.NaN else 0.0 }.isNaN())
}

@OptIn(ExperimentalUnsignedTypes::class)
private fun unsigned() {
    val values = uintArrayOf(2u, UInt.MAX_VALUE, 1u)
    check(values.min() == 1u && values.max() == UInt.MAX_VALUE)
    check(values.minByOrNull { it.toInt() } == UInt.MAX_VALUE)
    check(ulongArrayOf(0uL, ULong.MAX_VALUE).maxOrNull() == ULong.MAX_VALUE)
    check(ubyteArrayOf().minOrNull() == null)
}

fun box(): String {
    references()
    primitives()
    unsigned()
    return "OK"
}
