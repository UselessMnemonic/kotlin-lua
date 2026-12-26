fun shifts(n: Int, distance: Int, left: Int, signed: Int, unsigned: Int): Boolean =
    n shl distance == left && n shr distance == signed && n ushr distance == unsigned

class Bits {
    var calls = 0
    fun next() = ++calls
}

fun box(): String {
    val bits = Bits()
    if (bits.next() xor bits.next() != 3 || bits.calls != 2) return "evaluation"
    if (bits.next() shl bits.next() != 48 || bits.calls != 4) return "order"
    val n = bits.calls
    if (n.inv() != -5 || n and -5 != 0 || n or -5 != -1 || n xor -1 != -5) return "logic"
    if (!shifts(-3, 1, -6, -2, 2147483646)) return "signed"
    if (!shifts(-1, 32, -1, -1, -1)) return "zero"
    if (!shifts(-1, -1, -2147483648, -1, 1)) return "negative"
    if (!shifts(-2147483648, 33, 0, -1073741824, 1073741824)) return "minimum"
    if (!shifts(2147483647, 31, -2147483648, 0, 0)) return "maximum"
    return "OK"
}
