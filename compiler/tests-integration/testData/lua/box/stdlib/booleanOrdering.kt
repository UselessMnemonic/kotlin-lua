private var order = 0

private fun operand(id: Int, value: Boolean): Boolean {
    order = order * 10 + id
    return value
}

fun box(): String {
    check(operand(1, false) < operand(2, true))
    check(operand(3, true).compareTo(operand(4, false)) > 0)
    check(operand(5, false).compareTo(operand(6, false)) == 0)
    check(order == 123456)
    return "OK"
}
