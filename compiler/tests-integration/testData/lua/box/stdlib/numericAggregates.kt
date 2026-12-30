@OptIn(ExperimentalUnsignedTypes::class)
fun box(): String {
    check(intArrayOf(Int.MAX_VALUE, 1).sum() == Int.MIN_VALUE)
    check(longArrayOf(Long.MAX_VALUE, 1L).sum() == Long.MIN_VALUE)
    check(ubyteArrayOf(255u, 2u).sum() == 257u)
    check(uintArrayOf(UInt.MAX_VALUE, 1u).sum() == 0u)
    check(ulongArrayOf(ULong.MAX_VALUE, 2uL).sum() == 1uL)
    check(arrayOf(1, 2, 3).sum() == 6)
    check(listOf(4L, 5L).sum() == 9L)
    check(sequenceOf(1.25, 2.5).constrainOnce().sum() == 3.75)
    check(byteArrayOf(1, 2).average() == 1.5)
    check(listOf(1, 2).average() == 1.5)
    check(sequenceOf(1L, 2L, 3L).average() == 2.0)
    check(emptySequence<Double>().average().isNaN())
    var visits = 0
    val total = arrayOf(1, null, 2, null).sumOf { visits++; it ?: 0 }
    check(total == 3 && visits == 4)
    check("AB".sumOf { it.code } == 131)
    check(sequenceOf("a", "bc").sumOf { it.length.toLong() } == 3L)
    check(listOf(1, 2, 3).sumOf { it.toDouble() } == 6.0)
    return "OK"
}
