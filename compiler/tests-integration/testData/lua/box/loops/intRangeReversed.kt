fun box(): String {
    val min = -2147483647 - 1
    val max = 2147483647
    for (i in (min until min step 2).reversed()) return "underflow"
    for (i in (1 downTo 3 step 5).reversed()) return "empty"
    var count = 0
    for (i in (min..max step 2147483647).reversed()) {
        if (count == 0 && i != max - 1) return "endpoint"
        count++
    }
    if (count != 3) return "size"
    var n = 1
    for (i in (n++..++n step 2).reversed()) {
        if (i == 3) continue
        count += i
    }
    return if (n == 3 && count == 4) "OK" else "order"
}
