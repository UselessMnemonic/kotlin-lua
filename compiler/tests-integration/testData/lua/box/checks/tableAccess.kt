import kotlin.lua.LuaTable
import kotlin.lua.toUtf8

private class Token
private var order = 0
private fun mark(n: Int): Int {
    order = order * 10 + n
    return n
}
private fun table(value: Any): LuaTable {
    mark(1)
    return value as LuaTable
}

fun box(): String {
    val token = Token()
    table(token)[mark(2)] = mark(3)
    if (order != 123) return "order"
    val t = table(token)
    t[0] = false
    t[-1] = 7
    t["n".toUtf8()] = 42
    if (t[0] != false || t.get(-1) != 7 || t[2] != 3 || t["n".toUtf8()] != 42) return "keys"
    t.set(-1, null)
    if (t[-1] != null) return "delete"
    val a = arrayOf(3, 4)
    val storage = table(a)
    if (storage[1] != a[0] || storage[2] != a[1]) return "storage"
    storage[1] = 8
    if (a[0] != 8 || a.size != 2) return "write"
    return "OK"
}
