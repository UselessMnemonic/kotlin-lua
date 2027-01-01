// KT-66087
// IGNORE_BACKEND: JS_IR, JS_IR_ES6
// WITH_STDLIB
import kotlin.test.*

// A premature read is unspecified. Lua has no default value in an unwritten slot.
private val uninitialized: Int? = if (BACKEND_UNDER_TEST == "LUA") null else 0

object A {
    init {
        assertAUninitialized()
    }
    val a1 = 7
    val a2 = 12
}

// Check that A is initialized dynamically.
fun assertAUninitialized() {
    assertEquals(uninitialized, A.a1, "A.a1")
    assertEquals(uninitialized, A.a2, "A.a2")
}

object B {
    init {
        assertBUninitialized()
    }
    val b1 = A.a2
    val b2 = C.c1
}

// Check that B is initialized dynamically.
fun assertBUninitialized() {
    assertEquals(uninitialized, B.b1, "B.b1")
    assertEquals(uninitialized, B.b2, "B.b2")
}

object C {
    init {
        assertCUninitialized()
    }
    val c1 = 42
    val c2 = A.a1
    val c3 = B.b1
    val c4 = B.b2
}

// Check that C is initialized dynamically.
fun assertCUninitialized() {
    assertEquals(uninitialized, C.c1, "C.c1")
    assertEquals(uninitialized, C.c2, "C.c2")
    assertEquals(uninitialized, C.c3, "C.c3")
    assertEquals(uninitialized, C.c4, "C.c4")
}

fun box(): String {
    assertEquals(A.a1, C.c2, "A.a1 != C.c2")
    assertEquals(A.a2, C.c3, "A.a2 != C.c3")
    assertEquals(C.c1, C.c4, "C.c1 != C.c4")

    return "OK"
}
