import kotlin.lua.toWtf8

fun box(): String {
    val max = UInt.MAX_VALUE
    val native: dynamic = max
    if (native != 4294967295.0 || native != max || native == -1) return "magnitude"
    if (native <= 0 || native < max || native > max || native >= 4294967296.0) return "order"
    if (max == native) return "typed unsigned"
    val erased: Any = max
    if (erased == native) return "boxed"
    val s: dynamic = "abc".toWtf8()
    val two: dynamic = 2
    if (s.find(s, "bc".toWtf8()) !== two || s.find(s, "z".toWtf8()) !== null) return "one result"
    if (s === null || s != "abc".toWtf8() || s == "def".toWtf8()) return "identity"
    if (s == "abc") return "Kotlin String and LuaString"
    return "OK"
}
