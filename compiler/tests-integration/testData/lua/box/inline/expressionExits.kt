inline fun eval(block: () -> Int): Int = block()

fun choose(flag: Boolean): Int = 1 + eval { if (flag) return 42 else 4 }

fun escape(): Int = 1 + eval { return 9 }

fun loop(): Int {
    var result = 0
    outer@ for (i in 1..5) {
        result += eval {
            if (i == 2) continue@outer
            if (i == 4) break@outer
            i
        }
    }
    return result
}

fun box(): String {
    if (choose(true) != 42 || choose(false) != 5 || escape() != 9) return "return"
    return if (loop() == 4) "OK" else "FAIL"
}
