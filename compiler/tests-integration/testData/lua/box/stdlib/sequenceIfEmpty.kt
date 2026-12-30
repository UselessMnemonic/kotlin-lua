fun box(): String {
    var calls = 0
    val empty = emptySequence<Int>().ifEmpty { calls++; sequenceOf(17) }
    if (calls != 0 || empty.single() != 17 || empty.single() != 17 || calls != 2) return "fallback"
    val values = sequenceOf(1, 2, 3).ifEmpty { error("unexpected fallback") }
    if (values.toList() != listOf(1, 2, 3)) return "values"
    val nullable = sequenceOf<Int?>(null).ifEmpty { error("null is an element") }
    if (nullable.single() != null) return "nullable"
    return "OK"
}
