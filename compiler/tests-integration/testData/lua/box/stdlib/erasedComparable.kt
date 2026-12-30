private class Unordered

private enum class Suit { HEARTS, CLUBS }
private class Rank(val value: Int) : Comparable<Rank> {
    override fun compareTo(other: Rank) = other.value.compareTo(value)
}
private fun <T : Comparable<T>> compare(a: T, b: T) = a.compareTo(b)
private fun genericChecks(): String {
    if (compare(1, 2) >= 0) return "Int"
    if (compare(-0.0, 0.0) >= 0) return "signed zero"
    if (compare(Double.NaN, 1.0) <= 0) return "NaN"
    if (compare(false, true) >= 0) return "Boolean"
    if (compare('a', 'z') >= 0) return "Char"
    if (compare(Long.MAX_VALUE, Long.MAX_VALUE - 1L) <= 0) return "Long"
    if (compare(ULong.MAX_VALUE, 1uL) <= 0) return "ULong"
    if (compare(UInt.MAX_VALUE, 1u) <= 0) return "UInt"
    if (compare(UShort.MAX_VALUE, 1u.toUShort()) <= 0) return "UShort"
    if (compare(UByte.MAX_VALUE, 1u.toUByte()) <= 0) return "UByte"
    if (compare("a", "b") >= 0) return "String"
    if (compare(Suit.HEARTS, Suit.CLUBS) >= 0) return "enum"
    if (compare(Rank(1), Rank(2)) <= 0) return "class"
    return "OK"
}
fun box(): String {
    val generic = genericChecks()
    if (generic != "OK") return generic
    check((1 as Any) is Comparable<*>)
    check(('x' as Any) is Comparable<*>)
    check((1u as Any) is Comparable<*>)
    check((Suit.HEARTS as Any) is Comparable<*>)
    check((Unordered() as Any) !is Comparable<*>)
    return "OK"
}
