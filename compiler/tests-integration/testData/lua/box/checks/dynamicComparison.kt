import kotlin.lua.toUtf8

fun box(): String {
    val max = UInt.MAX_VALUE
    val native: dynamic = max
    // Check ordering before equality can smart-cast the dynamic receiver (see lua/README.md).
    if (native <= 0 || native < max || native > max || native >= 4294967296.0) return "order"
    if (native != 4294967295.0 || native != max || native == -1) return "magnitude"
    if (max == native) return "typed unsigned"
    val erased: Any = max
    if (erased == native) return "boxed"
    val s: dynamic = "abc".toUtf8()
    val two: dynamic = 2
    if (s.find(s, "bc".toUtf8()) !== two || s.find(s, "z".toUtf8()) !== null) return "one result"
    if (s === null || s != "abc".toUtf8() || s == "def".toUtf8()) return "identity"
    if (s == "abc") return "Kotlin String and LuaString"
    return "OK"
}
