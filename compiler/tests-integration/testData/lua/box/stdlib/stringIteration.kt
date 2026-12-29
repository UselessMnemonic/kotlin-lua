fun box(): String {
    var calls = 0
    fun source(): String {
        calls++
        return "a\u0000😀b"
    }
    var text = ""
    for (c in source()) {
        if (c == '\u0000') continue
        text += c
    }
    if (calls != 1 || text != "a😀b") return "iteration"
    for (c in "") return "empty"
    return "OK"
}
