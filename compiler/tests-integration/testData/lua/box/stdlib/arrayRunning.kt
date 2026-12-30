@OptIn(ExperimentalUnsignedTypes::class)
fun box(): String {
    val values = arrayOf("a", null, "c", null)
    val trace = values.runningFold("") { acc, item -> acc + (item ?: "-") }
    if (trace != listOf("", "a", "a-", "a-c", "a-c-")) return "nullable fold"
    if (values.runningReduce { _, item -> item } != values.asList()) return "nullable reduction"
    if (values.scanIndexed(0) { i, acc, _ -> acc + i } != listOf(0, 0, 1, 3, 6)) return "indices"
    if (intArrayOf().runningReduce { _, _ -> error("empty") }.isNotEmpty()) return "empty reduce"
    if (intArrayOf().scan(42) { _, _ -> error("empty") } != listOf(42)) return "empty scan"
    if (intArrayOf(4).runningReduceIndexed { _, _, _ -> error("singleton") } != listOf(4)) return "singleton"
    val numbers = intArrayOf(1, 2, 3)
    var seen = 0
    val same = numbers.onEachIndexed { i, e ->
        if (i == 0) numbers[1] = 5
        seen = seen * 10 + e
    }
    if (same !== numbers || seen != 153) return "live traversal"
    if (numbers.runningReduceIndexed { i, acc, n -> acc + i * n } != listOf(1, 6, 12)) return "reduce index"
    val unsigned = uintArrayOf(UInt.MAX_VALUE, 1u)
    if (unsigned.runningFoldIndexed(0u) { i, acc, x -> acc + x + i.toUInt() } !=
        listOf(0u, UInt.MAX_VALUE, 1u)) return "unsigned fold"
    if (unsigned.runningReduce { acc, x -> acc + x } != listOf(UInt.MAX_VALUE, 0u)) return "unsigned reduce"
    var letters = ""
    charArrayOf('O', 'K').onEach { letters += it }
    return letters
}
