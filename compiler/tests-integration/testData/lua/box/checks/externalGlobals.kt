import kotlin.lua.LuaString
import kotlin.lua.LuaTable
import kotlin.lua.toWtf8

external fun tonumber(text: LuaString): Int?
external fun type(value: dynamic): LuaString
external val math: LuaTable
external var f0: Int

fun box(): String {
    val parse = ::tonumber
    if (parse("42".toWtf8()) != 42 || tonumber("invalid".toWtf8()) != null) return "call"
    if (type(math) != "table".toWtf8() || type(math["abs".toWtf8()]) != "function".toWtf8()) return "property"
    f0 = 7
    f0++
    return if (f0 == 8) "OK" else "global"
}
