fun box(): String {
    val deque = ArrayDeque<Int?>(3)
    deque.addLast(1)
    deque.addLast(null)
    deque.addLast(3)
    if (deque.removeFirst() != 1) return "head"
    deque.addLast(4)
    if (deque.toList() != listOf(null, 3, 4)) return "wrap"
    deque.addFirst(0)
    deque.addAll(2, listOf(1, null))
    if (deque != listOf(0, null, 1, null, 3, 4)) return "growth"
    deque.subList(1, 4).clear()
    if (deque.removeLast() != 4 || deque.first() != 0 || deque.last() != 3) return "range"
    val copy = ArrayDeque(deque)
    deque.clear()
    if (copy != listOf(0, 3) || deque.removeFirstOrNull() != null) return "copy"
    try {
        deque.removeLast()
        return "empty"
    } catch (_: NoSuchElementException) {}
    try {
        ArrayDeque<Int>(-1)
        return "capacity"
    } catch (_: IllegalArgumentException) {}
    return "OK"
}
