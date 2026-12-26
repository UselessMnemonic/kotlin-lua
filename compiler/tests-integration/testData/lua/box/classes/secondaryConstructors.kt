open class Base {
    val original: Base
    var total = 1

    constructor(n: Int) {
        original = this
        total += n
    }
}

class Child private constructor(n: Int, delta: Int) : Base(n) {
    val initial = total

    init {
        total += delta
    }

    constructor(n: Int) : this(n, 2) {
        total += initial
    }

    constructor() : this(3) {
        total += 10
    }
}

fun box(): String {
    val child = Child()
    if (child.original !== child || child.initial != 4 || child.total != 20) return "delegation"
    return if (Child(4).total == 12 && Base(2).total == 3) "OK" else "allocation"
}
