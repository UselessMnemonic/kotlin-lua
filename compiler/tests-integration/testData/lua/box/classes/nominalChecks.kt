interface Named {
    fun read(): Int
}

interface Left : Named
interface Right : Named

abstract class Base : Left, Right
class Leaf : Base() {
    override fun read() = 7
}

class Other {
    fun read() = 7
}

fun matches(value: Any?): Boolean {
    if (value !is Named) return false
    return value.read() == 7 && value is Left && value is Right && value is Base && value is Leaf
}

fun nullable(value: Any?) = value is Named? && value !is Named

fun box(): String {
    val ok = matches(Leaf()) && !matches(Other()) && !matches(null) && !matches(false) &&
            !matches(7) && !matches("Leaf") && nullable(null) && !nullable(Other()) && !nullable(Leaf())
    return if (ok) "OK" else "FAIL"
}
