private fun <T> cursor(source: Array<T>): Iterator<T> = source.iterator()

private fun exhausted(it: Iterator<*>): Boolean {
    if (it.hasNext()) return false
    try {
        it.next()
        return false
    } catch (_: NoSuchElementException) {
        return !it.hasNext()
    }
}

fun box(): String {
    val array = arrayOf<Boolean?>(null, true, false, null)
    val first = cursor(array)
    val second = array.iterator()
    if (!first.hasNext() || !first.hasNext() || first.next() != null) return "initial null"
    array[1] = false
    if (first.next() != false || first.next() != false) return "mutation"
    if (!first.hasNext() || first.next() != null) return "trailing null"
    if (!exhausted(first) || !exhausted(first)) return "exhaustion"
    if (second.next() != null || !second.hasNext()) return "independent"
    if (!exhausted(arrayOf<Int>().iterator())) return "empty"
    return "OK"
}
