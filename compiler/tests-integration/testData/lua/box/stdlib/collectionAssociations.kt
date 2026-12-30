fun box(): String {
    val input = listOf("a", "bb", "c", "dd")
    var count = 0
    val lengths = input.associate { count++; it.length to it }
    check(count == 4 && lengths.keys.toList() == listOf(1, 2))
    check(lengths[1] == "c" && lengths[2] == "dd")
    val byLength = input.associateBy({ it.length }, { it + "!" })
    check(byLength[1] == "c!" && byLength[2] == "dd!")
    val values = listOf(1, null, 3, null)
    val grouped = values.groupBy { it == null }
    check(grouped[false] == listOf(1, 3) && grouped[true] == listOf(null, null))
    val destination = mutableMapOf(1 to mutableListOf("first"))
    check(input.groupByTo(destination, { it.length }, { it + "!" }) === destination)
    check(destination[1] == listOf("first", "a!", "c!"))
    val keys = values.associateWith { it ?: -1 }
    check(keys.size == 3 && keys[null] == -1)
    val extra = mutableMapOf("seed" to 0)
    check(input.associateWithTo(extra) { it.length } === extra && extra.size == 5)
    return "OK"
}
