import kotlin.lua.toUtf8

fun word(value: dynamic): UInt = value
fun optional(value: dynamic): UInt? = value
fun flag(value: dynamic): Boolean? = value
fun wide(value: dynamic): ULong = value
fun first(s: dynamic): Int = s.find(s, "bc".toUtf8())
fun box(): String {
    val b: dynamic = 255
    val s: dynamic = 65535
    val byte: UByte = b
    val short: UShort = s
    if (byte != UByte.MAX_VALUE || short != UShort.MAX_VALUE) return "small"
    val native: dynamic = UInt.MAX_VALUE
    if (word(native).toInt() != -1 || word(native) + 1u != 0u) return "bits"
    if (optional(native) != UInt.MAX_VALUE || optional(null) != null || optional(0) != 0u) return "nullable"
    if (native !is UInt || native is Int || native as? UInt != UInt.MAX_VALUE) return "classifier"
    val raw: dynamic = 4294967295.0
    if (raw is UInt || raw as? UInt != null) return "raw"
    val small: dynamic = UByte.MAX_VALUE
    val medium: dynamic = UShort.MAX_VALUE
    val large: dynamic = ULong.MAX_VALUE
    if (small as? UByte != UByte.MAX_VALUE || medium as? UShort != UShort.MAX_VALUE) return "small boxes"
    if (large is Long || large as? ULong != ULong.MAX_VALUE) return "large box"
    val erased: Any = UInt.MAX_VALUE
    val boxed: dynamic = erased
    if (boxed as? UInt != UInt.MAX_VALUE) return "box"
    if (wide(ULong.MAX_VALUE) != ULong.MAX_VALUE) return "exact"
    if (flag(null) != null || flag(false) != false || flag(0) != true) return "boolean"
    val text: dynamic = "abcd".toUtf8()
    val number: Int = first(text)
    if (number != 2) return "scalar"
    return "OK"
}
