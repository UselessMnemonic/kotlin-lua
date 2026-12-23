// EXPECTED: 4
fun box(): Int {
    val s: dynamic = "abcd"
    val stored = s.gmatch(s, ".")
    var count = 0
    outer@ for (letter in stored) {
        for (other in s.gmatch(s, ".")) {
            count++
            continue@outer
        }
    }
    return count
}
