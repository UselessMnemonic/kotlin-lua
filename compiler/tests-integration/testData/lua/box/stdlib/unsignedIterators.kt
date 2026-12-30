private fun <T> first(iterator: Iterator<T>): T = iterator.next()

@OptIn(ExperimentalUnsignedTypes::class)
fun box(): String {
    val bytes: Iterable<Any?> = ubyteArrayOf(UByte.MAX_VALUE)
    if (bytes.iterator().next() != UByte.MAX_VALUE || bytes.first() == 255) return "byte"
    val shorts: Collection<UShort> = ushortArrayOf(0u, UShort.MAX_VALUE)
    if (shorts.toList() != listOf<UShort>(0u, UShort.MAX_VALUE)) return "short"
    var sum = 0
    for (value in shorts) sum += value.toInt()
    if (sum != 65535) return "for"
    val words = uintArrayOf(2u, UInt.MAX_VALUE)
    val iterator = words.iterator()
    if (first(iterator) != 2u) return "direct"
    words[1] = 3u
    if (iterator.next() != 3u || iterator.hasNext()) return "live"
    try { iterator.next(); return "exhaustion" } catch (_: NoSuchElementException) {}
    val longs: Iterable<Any?> = ulongArrayOf(ULong.MAX_VALUE)
    if (longs.toList() != listOf(ULong.MAX_VALUE)) return "long"
    val signed = intArrayOf(-1, 2)
    val view: Iterable<Any?> = signed.asUIntArray()
    val cursor = view.iterator()
    if (cursor.next() != UInt.MAX_VALUE) return "view"
    signed[1] = 77
    if (cursor.next() != 77u) return "view write"
    val empty: Iterable<UInt> = uintArrayOf()
    if (empty.iterator().hasNext()) return "empty"
    return "OK"
}
