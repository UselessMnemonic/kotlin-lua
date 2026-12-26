interface Counter {
    fun read(): Int
}

class Factory(var base: Int) {
    fun create(delta: Int): Counter = object : Counter {
        val start = base
        override fun read() = base + start + delta
    }
}

fun local(seed: Int): Counter {
    class Local(val n: Int) : Counter {
        override fun read() = seed + n
    }
    return Local(1)
}

fun box(): String {
    val factory = Factory(2)
    val first = factory.create(3)
    val second = factory.create(4)
    factory.base = 5
    if (first === second || first.read() != 10 || second.read() != 11) return "capture"
    if (local(9).read() != 10 || local(1).read() != 2) return "local"
    return "OK"
}
