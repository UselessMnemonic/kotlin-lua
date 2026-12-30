fun box(): String {
    val elements = sequenceOf(3, null, 3, 2)
    if (elements.constrainOnce().toSet().joinToString() != "3, null, 2") return "set order"
    if (!emptySequence<Int>().toSet().isEmpty() || sequenceOf(3).toSet() != setOf(3)) return "small sets"
    val mutable = elements.toMutableSet()
    if (!mutable.remove(null) || mutable.size != 2) return "mutable set"
    val hashed = elements.toHashSet()
    if (null !in hashed || hashed.size != 3) return "hash set"

    val values = sequenceOf("a", "bb", "c")
    val lengths = values.associateBy { it.length }
    if (lengths.keys.joinToString() != "1, 2" || lengths[1] != "c") return "last wins"
    if (values.associate { it.length to it } != lengths) return "associate"
    if (values.associateBy({ it.length }, { "[$it]" })[1] != "[c]") return "associate transform"
    val destination = linkedMapOf(0 to "head")
    if (values.associateTo(destination) { it.length to it } !== destination) return "associateTo"
    if (values.associateByTo(destination) { it.length } !== destination) return "associateByTo"
    values.associateByTo(destination, { it.length }, { "[$it]" })
    if (destination.values.joinToString() != "head, [c], [bb]") return "destination order"
    val nullable = elements.associateWith { it ?: 0 }
    if (nullable[null] != 0 || elements.associateWithTo(mutableMapOf()) { it ?: 0 } != nullable) return "nullable keys"

    val grouped = values.constrainOnce().groupBy { it.length }
    if (grouped[1] != listOf("a", "c") || grouped[2] != listOf("bb")) return "groupBy"
    val converted = values.groupBy({ it.length }, { "[$it]" })
    if (converted[1] != listOf("[a]", "[c]")) return "group transform"
    val groups = mutableMapOf(1 to mutableListOf("head"))
    if (values.groupByTo(groups) { it.length } !== groups) return "groupByTo"
    values.groupByTo(groups, { it.length }, { "[$it]" })
    if (groups[1] != listOf("head", "a", "c", "[a]", "[c]")) return "group append"
    return "OK"
}
