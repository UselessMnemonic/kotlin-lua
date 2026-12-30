fun box(): String {
    val missing: List<Int>? = null
    if (!missing.orEmpty().isEmpty()) return "missing"
    val items: Collection<Int>? = listOfNotNull(1, null, 2, null)
    if (items.isNullOrEmpty() || items.size != 2) return "smart cast"
    if (items.orEmpty() !== items || items.ifEmpty { error("unexpected fallback") } !== items) return "identity"
    var calls = 0
    val fallback = emptyList<Int>().ifEmpty { calls++; items }
    if (fallback !== items || calls != 1) return "fallback"
    val values = mutableListOf<Int?>(1, null, 2)
    values.fill(null)
    if (values.size != 3 || values.any { it != null }) return "fill"
    return "OK"
}
