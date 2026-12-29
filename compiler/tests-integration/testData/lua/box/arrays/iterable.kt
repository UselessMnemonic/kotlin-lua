private class Values : Iterable<Boolean?> {
    val slots = arrayOf<Boolean?>(null, false, true, null)
    var starts = 0
    var checks = 0
    var reads = 0

    override fun iterator(): Iterator<Boolean?> {
        starts++
        return Cursor(this)
    }
}

private class Cursor(val values: Values) : Iterator<Boolean?> {
    var index = 0

    override fun hasNext(): Boolean {
        values.checks++
        return index < values.slots.size
    }

    override fun next(): Boolean? {
        values.reads++
        return values.slots[index++]
    }
}

private fun traverse(source: Iterable<Boolean?>, owner: Values): Int {
    var count = 0
    for (value in source) {
        count++
        if (owner.reads != count || owner.checks != count) return -1
        if (value == null) continue
        if (value) return -2
        owner.slots[2] = false
    }
    return count
}

fun box(): String {
    val values = Values()
    if (traverse(values, values) != 4) return "null, false or mutation"
    if (values.starts != 1 || values.checks != 5 || values.reads != 4) return "protocol"
    for (value in values) break
    if (values.starts != 2 || values.checks != 6 || values.reads != 5) return "break"
    return "OK"
}
