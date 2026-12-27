import kotlin.lua.*

private class Token
private fun answer() = 42
private fun table(x: Any?) = x as? LuaTable
private fun checked(x: Any) = x as LuaTable
private fun thread(x: Any?) = x is LuaThread
private fun number(x: Any?) = x is LuaNumber

fun box(): String {
    val token: Any = Token()
    val array: Any = arrayOf(1)
    val ref: Any = ::answer
    if (checked(token) !== token || table(array) !== array || table(ref) !== ref) return "identity"
    if (table(null) != null || table(false) != null || table({ 1 }) != null) return "negative"
    if (thread(token) || !number(1.5) || number(false)) return "kind"
    try {
        checked(1)
        return "unchecked"
    } catch (e: ClassCastException) {
        return "OK"
    }
}
