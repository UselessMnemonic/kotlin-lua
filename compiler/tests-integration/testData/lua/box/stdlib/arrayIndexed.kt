@OptIn(ExperimentalUnsignedTypes::class)
fun box(): String {
    val values = arrayOf<String?>("a", null, "b", "c", null)
    val (first, second, third, fourth, fifth) = values
    if (first != "a" || second != null || third != "b" || fourth != "c" || fifth != null) return "destructuring"
    val (x, _, z) = intArrayOf(1, 2, 3)
    if (x != 1 || z != 3 || uintArrayOf(0u, UInt.MAX_VALUE).component2() != UInt.MAX_VALUE) return "primitive components"
    try {
        return "expected component failure: " + intArrayOf(1).component2()
    } catch (_: IndexOutOfBoundsException) {
    }

    val positions = listOf(4, 2, 2, 1)
    val copied = values.sliceArray(positions)
    val selected = values.slice(positions)
    values[2] = "changed"
    if (copied.size != 4 || copied[0] != null || copied[1] != "b" || copied[2] != "b" || copied[3] != null) return "sliceArray"
    if (selected.size != 4 || selected[0] != null || selected[1] != "b" || selected[2] != "b" || selected[3] != null) return "slice"
    if (values.slice(2..1).size != 0 || values.sliceArray(1..2)[1] != "changed") return "object range"
    val ints = intArrayOf(1, 2, 3, 4, 5)
    if (ints.slice(1..3)[2] != 4 || ints.sliceArray(positions)[0] != 5) return "primitive slice"
    val unsigned = uintArrayOf(0u, UInt.MAX_VALUE, 2u)
    if (unsigned.slice(1..2)[0] != UInt.MAX_VALUE || unsigned.sliceArray(listOf(2, 0))[1] != 0u) return "unsigned slice"
    if (unsigned.sliceArray(1..1)[0] != UInt.MAX_VALUE) return "unsigned range"
    try {
        return "expected index failure: " + values.slice(listOf(-1)).size
    } catch (_: IndexOutOfBoundsException) {
    }
    return "OK"
}
