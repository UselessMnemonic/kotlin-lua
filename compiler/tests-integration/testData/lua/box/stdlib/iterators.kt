private class Values : AbstractIterator<Int?>() {
    var calls = 0

    override fun computeNext() {
        when (calls++) {
            0 -> setNext(null)
            1 -> setNext(42)
            else -> done()
        }
    }
}

fun box(): String {
    val values = Values()
    val indexed = values.withIndex()
    check(indexed.hasNext() && indexed.hasNext() && values.calls == 1)
    val first = indexed.next()
    check(first.index == 0 && first.value == null)
    val (index, value) = indexed.next()
    check(index == 1 && value == 42)
    check(!indexed.hasNext() && !indexed.hasNext() && values.calls == 3)
    try {
        indexed.next()
        return "missing exception"
    } catch (_: NoSuchElementException) {
    }
    var total = 0
    Values().forEach { total += it ?: 1 }
    check(total == 43)
    return "OK"
}
