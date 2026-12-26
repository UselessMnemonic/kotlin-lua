data class Key(val n: Int, val label: String, val enabled: Boolean?) {
    var ignored = 0
}
fun box(): String {
    val x = Key(7, "abc", true)
    val y: Any = Key(7, "abc", true)
    x.ignored++
    if (x != y || x === y || x == Key(7, "abc", null)) return "properties"
    if (x.hashCode() != (7 * 31 + 96354) * 31 + 1231 || x.hashCode() != y.hashCode()) return "hash"
    if (y.toString() != "Key(n=7, label=abc, enabled=true)") return "text"
    return "OK"
}
