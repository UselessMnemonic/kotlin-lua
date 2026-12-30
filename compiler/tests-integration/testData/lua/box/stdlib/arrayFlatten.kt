fun box(): String {
    val values = arrayOf(arrayOf(1, null), emptyArray(), arrayOf(null, 2, null))
    val flattened = values.flatten()
    values[0][0] = 9
    if (flattened != listOf(1, null, null, 2, null)) return "flatten"
    val parts = arrayOf(1 to "a", null to "b", 2 to null).unzip()
    if (parts.first != listOf(1, null, 2) || parts.second != listOf("a", "b", null)) return "unzip"
    val absent: Array<Int>? = null
    if (!absent.isNullOrEmpty() || !absent.orEmpty().isEmpty()) return "absent"
    val present = arrayOf(1)
    if (present.ifEmpty { return "evaluated" } !== present) return "identity"
    if (emptyArray<Int>().ifEmpty { present } !== present) return "fallback"
    return "OK"
}
