interface Cell {
    fun inc(): Int
}

fun make(start: Int): Cell {
    var count = start
    class Local : Cell {
        override fun inc() = ++count
    }
    val first = Local()
    val second = object : Cell {
        override fun inc() = ++count
    }
    val next = { ++count }
    count += 2
    return object : Cell {
        override fun inc() = first.inc() + next() + second.inc() + count
    }
}

fun box(): String {
    var n = 0
    fun next() = ++n
    if (next() != 1 || n != 1) return "local function"
    val a = make(1)
    val b = make(2)
    if (a.inc() != 21 || a.inc() != 33 || b.inc() != 25) return "shared"
    return "OK"
}
