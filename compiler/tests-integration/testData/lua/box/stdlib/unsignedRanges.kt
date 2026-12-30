fun box(): String {
    val start = UInt.MAX_VALUE - 1u
    val range = start..UInt.MAX_VALUE
    check(!range.isEmpty() && range.first == start && UInt.MAX_VALUE in range)
    check((start..<0u).isEmpty())
    check((0uL until 0uL).isEmpty())
    val large = ULong.MAX_VALUE - 2uL..ULong.MAX_VALUE
    check(large.last == ULong.MAX_VALUE && large == ULongRange(large.first, large.last))
    val iterator = large.iterator()
    check(iterator.next() == large.first)
    check(iterator.next() == large.first + 1uL)
    check(iterator.next() == large.last && !iterator.hasNext())
    return "OK"
}
