private fun <T> first(iterator: Iterator<T>): T = iterator.next()

fun box(): String {
    val ints = intArrayOf(4, 9).iterator()
    check(ints.nextInt() == 4 && first(ints) == 9 && !ints.hasNext())
    try {
        ints.nextInt()
        return "exhausted"
    } catch (_: NoSuchElementException) {}
    check(!ints.hasNext())
    check(first(booleanArrayOf(false).iterator()) == false)
    check(byteArrayOf(2).iterator().nextByte() == 2.toByte())
    check(shortArrayOf(3).iterator().nextShort() == 3.toShort())
    check(charArrayOf('x').iterator().nextChar() == 'x')
    check(longArrayOf(Long.MAX_VALUE).iterator().nextLong() == Long.MAX_VALUE)
    check(floatArrayOf(1.5f).iterator().nextFloat() == 1.5f)
    check(doubleArrayOf(2.5).iterator().nextDouble() == 2.5)
    return "OK"
}
