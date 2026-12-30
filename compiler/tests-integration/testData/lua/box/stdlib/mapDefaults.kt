@OptIn(ExperimentalStdlibApi::class)
fun box(): String {
    val data = mutableMapOf("x" to null, "y" to 2)
    var calls = 0
    val view = data.withDefault { calls++; it.length }
    if (view.getValue("x") != null || calls != 0) return "present"
    if (view.getValue("abc") != 3 || "abc" in data || calls != 1) return "default"
    if (data.getOrPutIfMissing("x") { 4 } != null) return "missing"
    if (data.getOrPutIfNull("x") { 5 } != 5 || view["x"] != 5) return "write"
    if ((data - "y").keys.toList() != listOf("x")) return "minus"
    return "OK"
}
