fun passByte(value: Byte): Byte = value
fun passShort(value: Short?): Short? = value
fun <T> identity(value: T): T = value
fun isByte(value: Any) = value is Byte
fun isShort(value: Any) = value is Short
fun isInt(value: Any) = value is Int

fun box(): String {
    val min: Byte = -128
    var b = passByte(127)
    if (b == min) return "byte"
    b = identity(min)
    if (b != min) return "generic"
    val max: Short = 32767
    val s: Short? = passShort(-32768)
    if (s == max || s == null || passShort(null) != null) return "nullable"
    val erased: Any = b
    if (!isByte(erased) || !isShort(erased) || !isInt(erased)) return "number"
    return "OK"
}
