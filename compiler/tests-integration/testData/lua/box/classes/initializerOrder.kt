class Counter(var value: Int) {
    val initial = value
    init { value++ }
    val next = value
    fun increment() { value++ }
}

fun box(): String {
    val a = Counter(1)
    val b = Counter(10)
    a.increment()
    return if (a.initial == 1 && a.next == 2 && a.value == 3 && b.value == 11) "OK" else "FAIL"
}
