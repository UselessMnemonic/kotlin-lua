open class Base(val start: Int = 2, val end: Int = start + 3) {
    open fun read(value: Int = end): Int = value
}

class Child(start: Int = 4) : Base(start) {
    override fun read(value: Int): Int = value + 1
}

fun Int.plusOffset(offset: Int = this + 2): Int = this + offset

fun box(): String {
    val child = Child()
    val base: Base = child
    if (base.read() != 8 || child.read() != 8 || child.read(0) != 1) return "dispatch"
    return if (Base().read() == 5 && 3.plusOffset() == 8) "OK" else "constructor"
}
