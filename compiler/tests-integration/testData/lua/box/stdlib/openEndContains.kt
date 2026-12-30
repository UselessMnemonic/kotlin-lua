private var log = ""

private fun record(n: Int): Int {
    log += n
    return n
}

fun box(): String {
    check(record(2) in record(1)..<record(3))
    check(log == "132")
    check(3 !in 1 until 3 && 3 in 1..3)
    check(Int.MIN_VALUE !in Int.MIN_VALUE..<Int.MIN_VALUE)
    check(Int.MAX_VALUE !in Int.MIN_VALUE until Int.MAX_VALUE)
    check(-1 in Int.MIN_VALUE..<0)
    check(1 !in 2..<1)
    return "OK"
}
