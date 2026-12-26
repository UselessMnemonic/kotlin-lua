class Count {
    var count = 1

    constructor(a: Int, b: Int = a + 2) {
        count += a + b
    }

    constructor() : this(4) {
        count += 1
    }
}

fun box(): String = if (Count().count == 12 && Count(1).count == 5) "OK" else "FAIL"
