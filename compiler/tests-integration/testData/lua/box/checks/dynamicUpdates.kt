fun box(): String {
    var x: dynamic = 7
    if (x++ != 7 || ++x != 9 || x-- != 9 || --x != 7) return "local"
    x += 5
    x -= 3
    x *= 2
    x /= 4
    if (x != 4.5) return "division"
    x %= 3
    if (x != 1.5) return "modulo"
    x += UByte.MAX_VALUE
    if (x != 256.5) return "unsigned"
    return "OK"
}
