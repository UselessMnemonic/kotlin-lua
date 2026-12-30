fun descending(start: Long): LongProgression = start downTo start - 5 step 2L

fun box(): String {
    var trace = ""
    val bound: (Long) -> Long = { x ->
        trace = "$trace$x;"
        x
    }
    var mixed = 0L
    for (x in -2..2L) mixed = mixed * 10 + (x + 3)
    if (mixed != 12345L) return "Int to Long"
    for (x in 2L downTo (-2).toByte()) mixed -= x
    if (mixed != 12345L) return "Long downTo Byte"
    val open = (-1).toShort()..<2L
    for (x in open) mixed += x + 1
    if (mixed != 12348L) return "Short until Long"
    for (x in 0L until Int.MIN_VALUE) return "empty mixed"
    val stored = descending(9007199254740997L)
    var total = 0L
    for (x in stored) total += x
    for (x in stored.reversed()) total -= x
    if (total != 0L) return "stored"
    var digits = 0L
    for (x in (bound(1L)..bound(10L) step bound(2L)).reversed()) {
        digits = digits * 10 + x
    }
    if (digits != 97531L || trace != "1;10;2;") return "aligned"
    val max = Long.MAX_VALUE
    val min = Long.MIN_VALUE
    for (x in (0L until min).reversed()) return "open minimum"
    for (x in (min downTo max step 2L).reversed()) return "empty"
    var count = 0
    for (x in max - 2..max) {
        if (x != max - 2 + count) return "high"
        count++
    }
    for (x in min + 2 downTo min) count++
    if (count != 6) return "endpoints"
    count = 0
    for (x in (min..max step max).reversed()) {
        if (count == 0 && x != max - 1 || count == 1 && x != -1L || count == 2 && x != min) return "span"
        count++
    }
    if (count != 3) return "count"
    var result = 0L
    outer@ for (x in (1L..<12L step 3L) step 2L) {
        for (i in 0..1) {
            if (x == 3L) continue@outer
            if (x == 9L) break@outer
            result += x
        }
    }
    if (result != 26L) return "jumps"
    var first: () -> Long = { 0L }
    for (x in 1L..2L) if (x == 1L) first = { x }
    if (first() != 1L) return "capture"
    try {
        for (x in 2L..1L step bound(0L) step bound(5L)) return "unreachable"
        return "step"
    } catch (e: IllegalArgumentException) {
        if (trace != "1;10;2;0;") return "order"
    }
    return "OK"
}
