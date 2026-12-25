class Trace {
    var count = 0
    val data = arrayOf(42)
    fun array(): Array<Int> {
        count++
        return data
    }
    fun index(): Int {
        count++
        return count
    }
    fun value(): Int {
        count++
        return 7
    }
}

fun write(t: Trace): Int = try {
    t.array()[t.index()] = t.value()
    0
} catch (e: IndexOutOfBoundsException) {
    t.count
}

fun read(a: Array<Int>, index: Int): Int = try {
    a[index]
} catch (e: IndexOutOfBoundsException) {
    -1
}

fun invalid(size: Int): Int = try {
    arrayOfNulls<Int>(size).size
} catch (e: IllegalArgumentException) {
    -1
}

fun box(): String {
    val t = Trace()
    val order = Trace()
    val elements = arrayOf(order.index(), order.index(), order.index())
    val ok = elements[0] == 1 && elements[1] == 2 && elements[2] == 3 &&
            write(t) == 3 && read(t.data, 0) == 42 && read(t.data, -1) == -1 &&
            read(t.data, 1) == -1 && read(t.data, 2147483647) == -1 && invalid(-1) == -1
    return if (ok) "OK" else "FAIL"
}
