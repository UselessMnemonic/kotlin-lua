fun box(): String {
    var calls = 0
    fun next(value: Boolean): Boolean {
        calls++
        return value
    }
    if (next(false) and next(true)) return "and"
    if (!(next(true) or next(false))) return "or"
    if (!(next(true) xor next(false)) || (next(true) xor next(true))) return "xor"
    if (calls != 8) return "calls"
    var flag = true
    fun clear(): Boolean {
        flag = false
        return true
    }
    if (!(flag and clear()) || flag) return "order"
    return "OK"
}
