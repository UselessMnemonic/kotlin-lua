// EXPECTED: 3
fun box(): Int {
    val s: dynamic = "abc"
    var count = 0
    if (count == 0)
        for (letter in if (count == 0) s.gmatch(s, ".") else s.gmatch(s, "z"))
            count++
    return count
}
