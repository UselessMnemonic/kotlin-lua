fun make(n: Int, init: (Int) -> Int) = Array(n, init)
fun box(): String {
    var steps = 0
    val a = Array<Int?>(4) { i ->
        steps++
        if (i == 1 || i == 3) null else i
    }
    if (steps != 4 || a.size != 4 || a[0] != 0 || a[1] != null || a[2] != 2 || a[3] != null) return "values"
    val b = make(3) { it + steps }
    val empty = Array(0) { steps++ }
    return if (empty.size == 0 && steps == 4 && b[2] == 6) "OK" else "FAIL"
}
