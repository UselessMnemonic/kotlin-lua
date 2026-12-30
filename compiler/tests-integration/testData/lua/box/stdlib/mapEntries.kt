fun box(): String {
    val map = linkedMapOf<String?, Int?>(null to 3, "a" to null, "b" to 1)
    if (map.toList() != listOf(null to 3, "a" to null, "b" to 1)) return "pairs"
    if (map.mapNotNull { it.value } != listOf(3, 1)) return "null"
    if (map.maxBy { it.value ?: 0 }.key != null) return "max"
    var calls = 0
    if (map.firstNotNullOf { calls++; it.key } != "a" || calls != 2) return "short circuit"
    val entries = map.asSequence()
    map["c"] = 4
    if (entries.last().value != 4) return "live"
    return "OK"
}
