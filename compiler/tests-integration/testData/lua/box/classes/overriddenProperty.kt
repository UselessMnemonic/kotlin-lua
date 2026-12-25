abstract class Base(start: Int) {
    private val offset = 1
    private fun adjust(n: Int) = n + offset
    open var value = start
    abstract fun read(): Int
    fun adjusted() = adjust(value)
}

class Derived : Base(5) {
    private val offset = 10
    override var value = 2
        get() = field + super.value
        set(n) {
            super.value = n
            field = n + 1
        }
    override fun read() = value + offset
}

fun update(base: Base): Int {
    base.value = 4
    return base.read()
}

fun box(): String {
    val d = Derived()
    return if (d.adjusted() == 8 && update(d) == 19 && d.value == 9) "OK" else "FAIL"
}
