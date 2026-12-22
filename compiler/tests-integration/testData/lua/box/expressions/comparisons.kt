fun check(x: Int, y: Int) = x < y && y >= x && x <= x && x != y && !(y < x)
fun box() = if (check(-1, 2) && !check(3, 3)) "OK" else "FAIL"
