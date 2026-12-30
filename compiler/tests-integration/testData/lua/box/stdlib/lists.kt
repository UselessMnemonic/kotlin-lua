private fun checkBounds(action: () -> Unit) {
    try {
        action()
        error("Expected IndexOutOfBoundsException")
    } catch (_: IndexOutOfBoundsException) {}
}

fun box(): String {
    val empty = emptyList<Int>()
    check(empty.isEmpty() && empty.size == 0 && empty == listOf<Int>())
    check(empty.hashCode() == 1 && empty.toString() == "[]")
    check(!empty.iterator().hasNext())
    checkBounds { empty[0] }
    check(listOf(42)[0] == 42)
    val values = listOf(1, null, 3, null)
    check(values.size == 4 && !values.isEmpty())
    check(values.contains(null) && values.containsAll(listOf(3, null)))
    check(values[1] == null && values[3] == null)
    check(values.indexOf(null) == 1 && values.lastIndexOf(null) == 3)
    check(values == listOf(1, null, 3, null))
    check(values.hashCode() == 953405)
    check(values.toString() == "[1, null, 3, null]")
    var count = 0
    for (element in values) {
        if (count == 2) check(element == 3)
        count++
    }
    check(count == 4)
    val it = values.listIterator(4)
    check(!it.hasNext() && it.hasPrevious() && it.previous() == null)
    check(it.previousIndex() == 2 && it.nextIndex() == 3)
    check(it.previous() == 3 && it.next() == 3)
    val array = arrayOf(1, 2, 3, 4)
    val slice = array.asList().subList(1, 4).subList(0, 2)
    array[2] = 9
    check(slice == listOf(2, 9))
    checkBounds { slice[-1] }
    checkBounds { slice[2] }
    checkBounds { slice.listIterator(3) }
    return "OK"
}
