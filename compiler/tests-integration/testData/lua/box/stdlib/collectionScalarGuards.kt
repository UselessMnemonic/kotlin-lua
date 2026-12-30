private class Letters : List<Char> {
    var calls = 0
    override val size get() = 1
    override fun isEmpty() = false
    override fun get(index: Int) = 'a'
    override fun contains(element: Char): Boolean {
        calls++
        return element == 'a'
    }
    override fun indexOf(element: Char) = if (contains(element)) 0 else -1
    override fun lastIndexOf(element: Char) = indexOf(element)
    override fun containsAll(elements: Collection<Char>): Boolean = error("unused")
    override fun iterator(): Iterator<Char> = error("unused")
    override fun listIterator(): ListIterator<Char> = error("unused")
    override fun listIterator(index: Int): ListIterator<Char> = error("unused")
    override fun subList(fromIndex: Int, toIndex: Int): List<Char> = error("unused")
}

private class Numbers : MutableCollection<UInt?> {
    var calls = 0
    override val size get() = 2
    override fun isEmpty() = false
    override fun contains(element: UInt?) = element == null || element == 1u
    override fun remove(element: UInt?): Boolean {
        calls++
        return contains(element)
    }
    override fun iterator(): MutableIterator<UInt?> = error("unused")
    override fun add(element: UInt?): Boolean = error("unused")
    override fun addAll(elements: Collection<UInt?>): Boolean = error("unused")
    override fun clear(): Unit = error("unused")
    override fun removeAll(elements: Collection<UInt?>): Boolean = error("unused")
    override fun retainAll(elements: Collection<UInt?>): Boolean = error("unused")
    override fun containsAll(elements: Collection<UInt?>): Boolean = error("unused")
}

@Suppress("UNCHECKED_CAST")
fun box(): String {
    val letters = Letters()
    val list: List<Any?> = letters
    check(!list.contains(97) && list.indexOf(null) == -1 && list.lastIndexOf("a") == -1)
    check(letters.calls == 0)
    check(letters.contains('a') && list.indexOf('a') == 0 && list.lastIndexOf('a') == 0)
    check(letters.calls == 3)

    val numbers = Numbers()
    val collection = numbers as MutableCollection<Any?>
    check(!collection.contains(1) && !collection.remove(1uL) && numbers.calls == 0)
    check(collection.remove(null) && collection.remove(1u) && numbers.calls == 2)
    return "OK"
}
