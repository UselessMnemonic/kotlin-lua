private fun checkList(): String {
    val xs = mutableListOf<Int?>(1, null, 3)
    xs.add(1, 2)
    if (xs.removeAt(0) != 1 || xs.size != 3 || xs[1] != null) return "removeAt"
    if (xs.toString() != "[2, null, 3]") return "toString"
    if (xs != listOf(2, null, 3) || xs.hashCode() != listOf(2, null, 3).hashCode()) return "equals"
    val view = xs.subList(1, 3)
    view[0] = 4
    view.add(null)
    if (xs != listOf(2, 4, 3, null)) return "view"
    val it = xs.listIterator(1)
    it.add(7)
    if (it.next() != 4) return "next"
    it.set(null)
    if (it.previous() != null) return "previous"
    it.remove()
    if (xs != listOf(2, 7, 3, null)) return "iterator"
    val copy = ArrayList(xs)
    copy.retainAll(listOf(2, 3, null))
    if (copy != listOf(2, 3, null)) return "retain"
    copy.clear()
    copy.trimToSize()
    copy.ensureCapacity(20)
    if (!copy.addAll(xs) || copy != xs) return "addAll"
    try {
        copy[4]
        return "bounds"
    } catch (_: IndexOutOfBoundsException) {}
    try {
        it.next()
        xs.clear()
        it.next()
        return "concurrent"
    } catch (_: ConcurrentModificationException) {}
    val empty = mutableListOf<Int>()
    val result = arrayListOf(1, 2)
    empty.addAll(result)
    if (empty != result || arrayListOf<Int>().size != 0) return "factories"
    return "OK"
}

private class Slice : AbstractList<Int>() {
    override val size: Int get() = 3
    override fun get(index: Int): Int = when (index) {
        0, 2 -> 7
        1 -> 8
        else -> throw IndexOutOfBoundsException()
    }
}

private class Backed : AbstractMutableList<Int>() {
    private val data = mutableListOf<Int>()
    override val size: Int get() = data.size
    override fun get(index: Int): Int = data[index]
    override fun set(index: Int, element: Int): Int = data.set(index, element)
    override fun add(index: Int, element: Int) {
        data.add(index, element)
        modCount++
    }
    override fun removeAt(index: Int): Int {
        val removed = data.removeAt(index)
        modCount++
        return removed
    }
}

private fun checkAbstractList(): String {
    val xs = Slice()
    if (xs.toString() != "[7, 8, 7]") return "text"
    if (!xs.contains(8) || !xs.containsAll(listOf(8, 7))) return "contains"
    if (xs.indexOf(7) != 0 || xs.lastIndexOf(7) != 2) return "index"
    if (xs.subList(1, 3) != listOf(8, 7)) return "slice"
    val ys = Backed()
    ys.addAll(xs)
    if (!ys.removeAll(listOf(7)) || ys != listOf(8)) return "removeAll"
    val zs = MutableList(4) { it }
    if (!zs.retainAll { it > 1 } || zs != List(2) { it + 2 }) return "retainAll"
    return "OK"
}

fun box(): String {
    val result = checkList()
    return if (result == "OK") checkAbstractList() else result
}
