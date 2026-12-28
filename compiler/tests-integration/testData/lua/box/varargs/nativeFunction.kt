import kotlin.lua.LuaFunction
import kotlin.lua.toWtf8

private class Callable : () -> Int {
    override fun invoke() = 3
}

private fun answer() = 42
private fun native(value: Any?) = value as? LuaFunction
private fun required(value: Any) = value as LuaFunction
private fun count(vararg values: dynamic) = values.size
private fun forward(f: LuaFunction, s: dynamic): dynamic = f(s, "bc".toWtf8())

fun box(): String {
    val lambda = { 42 }
    val f = required(lambda)
    if (native(lambda) !== f || f() != 42) return "lambda"
    val marker: Function<*> = f
    if (marker !== lambda || marker !is LuaFunction) return "identity"
    if (native(null) != null || native(::answer) != null || native(Callable()) != null) return "table"
    try {
        required(::answer)
        return "cast"
    } catch (e: ClassCastException) {
        // A reference needs a forwarding lambda at a native-only boundary.
    }
    val s: dynamic = "abcd".toWtf8()
    val find = required(s.find)
    val sub = required(s.sub)
    val format = required(s.format)
    val byte = required(s.byte)
    val pattern = "bc".toWtf8()
    val saved = forward(find, s)
    if (count(*forward(find, s)) != 2 || count(*saved) != 1) return "forward"
    if (count(*byte(s, 2, 1)) != 0 || count(*find(s, "z".toWtf8())) != 1) return "arity"
    if (sub(s, *find(s, pattern)) != pattern) return "tail"
    if (format("%d:%d:%d".toWtf8(), *find(s, pattern), 7) != "2:3:7".toWtf8()) return "mixed"
    val bounds = arrayOf(2, 3)
    if (sub(s, *bounds) != pattern) return "array"
    return "OK"
}
