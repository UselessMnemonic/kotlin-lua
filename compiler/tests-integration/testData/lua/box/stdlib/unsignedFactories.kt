@OptIn(ExperimentalUnsignedTypes::class)
fun box(): String {
    var calls = 0
    val a = UIntArray(3) { ++calls; it.toUInt() + UInt.MAX_VALUE }
    if (calls != 3 || a.size != 3 || a[0] != UInt.MAX_VALUE || a[2] != 1u) return "initialization"
    if (UByteArray(0) { error("empty") }.isNotEmpty()) return "empty"
    if (UShortArray(1) { UShort.MAX_VALUE }[0] != UShort.MAX_VALUE) return "short"
    if (ULongArray(1) { ULong.MAX_VALUE }[0] != ULong.MAX_VALUE) return "long"
    val b: Collection<UInt> = a
    if (b.isEmpty() || b.size != 3 || UInt.MAX_VALUE !in b || b.contains(2u)) return "collection"
    return "OK"
}
