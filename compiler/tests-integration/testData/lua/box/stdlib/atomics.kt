@file:OptIn(ExperimentalAtomicApi::class)

import kotlin.concurrent.atomics.*

private data class Value(val id: Int)

fun box(): String {
    val initial = Value(1)
    val reference = AtomicReference<Value?>(initial)
    check(!reference.compareAndSet(Value(1), null))
    check(reference.compareAndExchange(initial, null) === initial)
    check(reference.load() == null)

    val counter = AtomicLong(Long.MAX_VALUE)
    check(counter.fetchAndAdd(1L) == Long.MAX_VALUE)
    check(counter.load() == Long.MIN_VALUE)

    val source = arrayOf<Value?>(null, initial, null)
    val array = AtomicArray(source)
    source[1] = null
    check(array.size == 3 && array.loadAt(1) === initial)
    check(array.compareAndSetAt(2, null, initial))
    check(array.exchangeAt(2, null) === initial)

    val ints = AtomicIntArray(2) { it }
    check(ints.updateAndFetchAt(1) { it + 1 } == 2)
    try {
        ints.loadAt(2)
        return "missing bounds check"
    } catch (_: IndexOutOfBoundsException) {
        return "OK"
    }
}
