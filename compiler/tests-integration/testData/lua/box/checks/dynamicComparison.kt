fun box(): String {
    val max = UInt.MAX_VALUE
    val native: dynamic = max
    if (native != 4294967295.0 || native != max || native == -1) return "magnitude"
    if (native <= 0 || native < max || native > max || native >= 4294967296.0) return "order"
    if (max == native) return "typed unsigned"
    val erased: Any = max
    if (erased == native) return "boxed"
    val s: dynamic = "abc"
    val two: dynamic = 2
    if (s.find(s, "bc") !== two || s.find(s, "z") !== null) return "one result"
    if (s === null || s != "abc" || s == "def") return "identity"
    return "OK"
}
