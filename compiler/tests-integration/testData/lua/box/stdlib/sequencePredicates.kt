@OptIn(ExperimentalStdlibApi::class)
@Suppress("DEPRECATION")
fun box(): String {
    var reads = 0
    val values = sequenceOf(1, 1, 3).onEach { reads++ }
    check(!values.allDistinct() && reads == 2)
    check(!values.allEqual() && reads == 5)
    check(sequenceOf("a", "z").allEqualBy { it.length })
    check(!sequenceOf("a", "z").allDistinctBy { it.length })

    val mixed = sequenceOf<Any?>(1, "two", null, "three")
    check(mixed.filterIsInstance<String>().toList() == listOf("two", "three"))
    check(mixed.filterIsInstance<String?>().toList() == listOf("two", null, "three"))
    check(sequenceOf(1, null).requireNoNulls().first() == 1)
    check(values.sumBy { -it } == -5 && values.sumByDouble { it * 0.5 } == 2.5)
    return "OK"
}
