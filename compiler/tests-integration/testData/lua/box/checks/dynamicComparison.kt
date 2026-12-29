import kotlin.lua.toUtf8

fun box(): String {
    val max = UInt.MAX_VALUE
    val native: dynamic = max
    val magnitude: dynamic = max.toDouble()
    if (magnitude <= 0 || magnitude != 4294967295.0) return "magnitude"
    if (native == magnitude || native == -1 || native != max) return "dynamic equality"
    if (max != native) return "typed unsigned"
    val erased: Any = max
    if (erased != native) return "boxed"
    val forwarded: dynamic = erased
    if (forwarded !== erased) return "identity"
    val s: dynamic = "abc".toUtf8()
    val two: dynamic = 2
    if (s.find(s, "bc".toUtf8()) !== two || s.find(s, "z".toUtf8()) !== null) return "one result"
    if (s === null || s != "abc".toUtf8() || s == "def".toUtf8()) return "identity"
    if (s == "abc") return "Kotlin String and LuaString"
    return "OK"
}
