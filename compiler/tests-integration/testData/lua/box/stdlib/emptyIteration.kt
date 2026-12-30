fun box(): String {
    val list = emptyList<String>()
    val iterator = list.listIterator()
    check(!iterator.hasNext() && !iterator.hasPrevious())
    check(iterator.previousIndex() == -1 && iterator.nextIndex() == 0)
    try {
        iterator.previous()
        return "previous"
    } catch (_: NoSuchElementException) {}
    try {
        list.listIterator(1)
        return "position"
    } catch (_: IndexOutOfBoundsException) {}
    for (cursor in listOf(iterator, emptySet<String>().iterator(), emptySequence<String>().iterator())) {
        check(!cursor.hasNext())
        try {
            cursor.next()
            return "next"
        } catch (_: NoSuchElementException) {}
    }
    return "OK"
}
