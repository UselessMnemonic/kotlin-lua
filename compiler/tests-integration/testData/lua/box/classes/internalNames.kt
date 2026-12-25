open class Base(val x: Int)

class Example : Base(1) {
    fun x() = 2
    val y get() = 3
    val getY = 4
    fun getY() = 5
    val getY_0 = 6
    val __index = 7
    fun __eq() = 8
    fun __call() = 9
}

fun box(): String {
    val e = Example()
    val ok = e.x == 1 && e.x() == 2 && e.y == 3 && e.getY == 4 && e.getY() == 5 &&
            e.getY_0 == 6 && e.__index == 7 && e.__eq() == 8 && e.__call() == 9 && e.equals(e)
    return if (ok) "OK" else "FAIL"
}
