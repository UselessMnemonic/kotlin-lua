fun box(): String {
    var x: dynamic = 7
    if (x++ != 7 || ++x != 9 || x-- != 9 || --x != 7) return "local"
    x += 5
    x -= 3
    x *= 2
    x /= 4
    val division = x
    x %= 3
    val modulo = x
    x += UByte.MAX_VALUE.toInt()
    if (division != 4.5 || modulo != 1.5) return "fraction"
    if (x != 256.5) return "unsigned"
    return "OK"
}
