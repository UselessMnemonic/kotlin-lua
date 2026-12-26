data class Key(val n: Int, val label: String, val enabled: Boolean?) {
    var ignored = 0
}
data class Bag(val members: Array<Int?>)
data class Reading(val value: Double)

fun box(): String {
    val x = Key(7, "abc", true)
    val y: Any = Key(7, "abc", true)
    x.ignored++
    if (x != y || x === y || x == Key(7, "abc", null)) return "properties"
    if (x.hashCode() != (7 * 31 + 96354) * 31 + 1231 || x.hashCode() != y.hashCode()) return "hash"
    if (y.toString() != "Key(n=7, label=abc, enabled=true)") return "text"
    if (Reading(Double.NaN) != Reading(Double.NaN) || Reading(-0.0) == Reading(0.0)) return "structural"
    val bag = Bag(arrayOf(1, null))
    if (bag.hashCode() != 992 || bag.toString() != "Bag(members=[1, null])") return "array"
    bag.members[0] = null
    if (bag.hashCode() != 961) return "mutation"
    val native: dynamic = x
    if (!native.equals(native, y) || native.hashCode(native) != x.hashCode() || native.toString(native) != x.toString()) return "methods"
    if (native != y || native === y) return "native"
    return "OK"
}
