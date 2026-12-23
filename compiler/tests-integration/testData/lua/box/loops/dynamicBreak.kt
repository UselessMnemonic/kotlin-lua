// EXPECTED: 2
fun box(): Int {
    val s: dynamic = "abc"
    var count = 0
    outer@ for (letter in s.gmatch(s, ".")) {
        count++
        if (count == 1) continue
        while (true) {
            break@outer
        }
    }
    return count
}
