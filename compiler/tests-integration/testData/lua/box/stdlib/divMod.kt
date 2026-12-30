fun box(): String {
    val values = intArrayOf(-10, 10)
    for (value in values) {
        val divisor = if (value < 0) 3 else -3
        if (value.floorDiv(divisor) != -4 || value.mod(divisor) != divisor / 3 * 2) return "int"
        if (value.toLong().floorDiv(divisor) != -4L || value.toLong().mod(divisor) != value.mod(divisor)) return "long"
        if (value.toDouble().mod(divisor.toDouble()) != value.mod(divisor).toDouble()) return "double"
    }
    return "OK"
}
