private class SizedCollection : AbstractCollection<Int>() {
    var reads = 0
    var count = 3
    override val size: Int get() {
        reads++
        return count
    }
    override fun iterator(): Iterator<Int> = error("indices must not traverse the collection")
}

private fun bounds(range: IntRange, length: Int): Boolean =
    range.first == 0 && range.last == length - 1 && range.isEmpty() == (length == 0)

@OptIn(ExperimentalUnsignedTypes::class)
fun box(): String {
    val collection = SizedCollection()
    val original = collection.indices
    collection.count = 0
    if (!bounds(original, 3) || !bounds(collection.indices, 0) || collection.reads != 2) return "collection"
    val text: CharSequence = "A😀B"
    if (!bounds(text.indices, 4) || !bounds("".indices, 0)) return "text"

    val values = arrayOf<Int?>(null, 1, null)
    if (!bounds(values.indices, 3) || !bounds(emptyArray<String>().indices, 0)) return "objects"
    if (!bounds(IntArray(2).indices, 2) || !bounds(ByteArray(0).indices, 0)) return "primitive"
    if (!bounds(uintArrayOf(0u, UInt.MAX_VALUE).indices, 2) || !bounds(ULongArray(0).indices, 0)) return "unsigned"
    var sum = 0
    for (index in original.reversed() step 2) sum += index
    var reversed = 0
    for (i in uintArrayOf(1u, 2u, 3u).indices.reversed()) reversed = reversed * 10 + i
    if (reversed != 210) return "unsigned loop"
    if (sum != 2 || collection.reads != 2) return "materialized"
    if (values.lastIndexOf(null) != 2 || uintArrayOf(2u, 1u, 2u).indexOfLast { it == 2u } != 2) return "reverse search"
    return "OK"
}
