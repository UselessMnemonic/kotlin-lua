fun box(): String {
    val values = mutableMapOf<String?, Int?>("present" to 1, "empty" to null)
    var defaults = 0
    if (values.getOrPut("present") { defaults++; 2 } != 1 || defaults != 0) return "eager"
    if (values.getOrPut("empty") { defaults++; 3 } != 3 || values["empty"] != 3) return "null replacement"
    if (values.getOrPut(null) { defaults++; null } != null || !values.containsKey(null)) return "null insertion"
    if (values.getOrPut(null) { defaults++; 4 } != 4 || defaults != 3) return "null key"
    values += "present" to 7
    if (values["present"] != 7) return "plusAssign"
    try {
        values.getOrPut("failure") { throw IllegalArgumentException() }
        return "exception"
    } catch (_: IllegalArgumentException) {}
    return if (values.containsKey("failure")) "inserted" else "OK"
}
