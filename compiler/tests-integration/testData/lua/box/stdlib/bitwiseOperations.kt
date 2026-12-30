import kotlin.experimental.*

private fun testByte(a: Byte, b: Byte) {
    check((a and b).toInt() == 1)
    check((a or b).toInt() == -1)
    check((a xor b).toInt() == -2)
    check(a.inv().toInt() == 126)
}

private fun testShort(a: Short, b: Short) {
    check((a and b).toInt() == 1)
    check((a or b).toInt() == -1)
    check((a xor b).toInt() == -2)
    check(a.inv().toInt() == 32766)
}

fun box(): String {
    testByte(-127, 127)
    testShort(-32767, 32767)
    return "OK"
}
