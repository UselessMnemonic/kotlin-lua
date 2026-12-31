// WITH_STDLIB
// KT-66079
// IGNORE_BACKEND: JS_IR, JS_IR_ES6
import kotlin.test.*

fun box(): String {
    val limit = if (BACKEND_UNDER_TEST == "LUA") 9.223372036854776E18.toFloat() else 9.223372E18f
    assertEquals(limit, Long.MAX_VALUE.toFloat())
    assertEquals(-limit, Long.MIN_VALUE.toFloat())

    assertEquals(-2.147483648E9, Int.MIN_VALUE.toDouble())
    assertEquals(2.147483647E9, Int.MAX_VALUE.toDouble())

    assertEquals(2147483647, Double.MAX_VALUE.toInt())
    assertEquals(0, Float.MIN_VALUE.toLong())

    assertEquals(9223372036854775807, Float.MAX_VALUE.toLong())
    assertEquals(0, Double.MIN_VALUE.toInt())

    return "OK"
}
