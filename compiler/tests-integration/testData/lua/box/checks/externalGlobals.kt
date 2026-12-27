import kotlin.lua.LuaTable

external fun tonumber(text: String): Int?
external fun type(value: dynamic): String
external val math: LuaTable
external var f0: Int

fun box(): String {
    val parse = ::tonumber
    if (parse("42") != 42 || tonumber("invalid") != null) return "call"
    if (type(math) != "table" || type(math["abs"]) != "function") return "property"
    f0 = 7
    f0++
    return if (f0 == 8) "OK" else "global"
}
