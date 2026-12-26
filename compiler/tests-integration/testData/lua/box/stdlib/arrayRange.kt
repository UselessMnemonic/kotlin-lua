fun box(): String {
    val values = arrayOf<Int?>(1, null)
    var calls = 0
    if (values.getOrElse(1) { calls++; 9 } != null || calls != 0) return "null slot"
    if (values.getOrElse(-1) { calls++; it } != -1 || calls != 1) return "fallback"
    if (values.getOrNull(2) != null || values.getOrNull(0) != 1) return "bounds"
    val numbers = intArrayOf(1, 2)
    if (numbers.getOrNull(-1) != null || numbers.getOrNull(2) != null) return "primitive bounds"
    if (numbers.getOrElse(2) { it + 3 } != 5 || numbers.getOrElse(0) { 7 } != 1) return "primitive fallback"
    return "OK"
}
